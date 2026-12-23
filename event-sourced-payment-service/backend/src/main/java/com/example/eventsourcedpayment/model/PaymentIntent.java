package com.example.eventsourcedpayment.model;

import com.example.eventsourcedpayment.exceptions.DomainInvariantException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Event-sourced aggregate that derives payment state and enforces payment invariants.
 */
public final class PaymentIntent {

    private static final Pattern CURRENCY_PATTERN = Pattern.compile("[A-Z]{3}");
    private static final int MAX_MONETARY_PRECISION = 19;
    private static final int MONETARY_SCALE = 2;

    private UUID paymentId;
    private String orderId;
    private PaymentStatus status;
    private BigDecimal initiatedAmount = BigDecimal.ZERO;
    private String currency;
    private BigDecimal authorizedAmount = BigDecimal.ZERO;
    private BigDecimal capturedAmount = BigDecimal.ZERO;
    private BigDecimal refundedAmount = BigDecimal.ZERO;
    private Instant authorizationExpiresAt;
    private String idempotencyKey;
    private boolean captureStarted;
    private long version;

    private PaymentIntent() {
    }

    /**
     * Creates an aggregate by folding ordered payment events.
     *
     * @param events payment events ordered by aggregate version
     * @return rehydrated aggregate
     */
    public static PaymentIntent rehydrate(List<PaymentEvent> events) {
        Objects.requireNonNull(events, "events must not be null");
        final PaymentIntent payment = new PaymentIntent();
        events.forEach(payment::apply);
        return payment;
    }

    /**
     * Creates and validates an initiated payment aggregate.
     *
     * @param event initiation event
     * @return aggregate containing the initiation event
     */
    public static PaymentIntent initiate(PaymentInitiated event) {
        Objects.requireNonNull(event, "event must not be null");
        requirePositiveMoney(event.amount(), "initiation");
        requireCurrency(event.currency());
        requireText(event.orderId(), "orderId");
        requireText(event.idempotencyKey(), "idempotencyKey");
        return rehydrate(List.of(event));
    }

    /**
     * Validates and creates an authorization event.
     *
     * @param event event to validate against the current aggregate
     * @param commandCurrency currency supplied by the caller
     * @return validated authorization event
     */
    public PaymentAuthorized authorize(PaymentAuthorized event, String commandCurrency) {
        requireEventIdentity(event);
        requireStatus(PaymentStatus.INITIATED, "authorize");
        requireCurrencyMatch(commandCurrency);
        requirePositiveMoney(event.authorizedAmount(), "authorization");
        requireText(event.authorizationRef(), "authorizationRef");
        requirePresent(event.expiresAt(), "expiresAt");
        if (!event.expiresAt().isAfter(event.occurredAt())) {
            throw invariant("AUTHORIZATION_EXPIRED", "Authorization expiry must be after the authorization time");
        }
        return event;
    }

    /**
     * Validates and creates an authorization failure event.
     *
     * @param event event to validate against the current aggregate
     * @return validated authorization failure event
     */
    public PaymentAuthorizationFailed failAuthorization(PaymentAuthorizationFailed event) {
        requireEventIdentity(event);
        requireStatus(PaymentStatus.INITIATED, "fail authorization");
        requireText(event.declineCode(), "declineCode");
        requireText(event.reason(), "reason");
        return event;
    }

    /**
     * Validates an authorization failure and its command currency.
     *
     * @param event event to validate against the current aggregate
     * @param commandCurrency currency supplied by the caller
     * @return validated authorization failure event
     */
    public PaymentAuthorizationFailed failAuthorization(
            PaymentAuthorizationFailed event,
            String commandCurrency) {
        requireCurrencyMatch(commandCurrency);
        return failAuthorization(event);
    }

    /**
     * Validates and creates a capture event.
     *
     * @param event event to validate against the current aggregate
     * @param commandCurrency currency supplied by the caller
     * @return validated capture event
     */
    public PaymentCaptured capture(PaymentCaptured event, String commandCurrency) {
        requireEventIdentity(event);
        requireStatus(PaymentStatus.AUTHORIZED, "capture");
        requireCurrencyMatch(commandCurrency);
        requirePositiveMoney(event.capturedAmount(), "capture");
        requireText(event.captureRef(), "captureRef");
        if (authorizationExpiresAt == null || !event.occurredAt().isBefore(authorizationExpiresAt)) {
            throw invariant("AUTHORIZATION_EXPIRED", "The authorization is expired");
        }
        final BigDecimal resultingAmount = capturedAmount.add(event.capturedAmount());
        if (resultingAmount.compareTo(authorizedAmount) > 0) {
            throw invariant("CAPTURE_LIMIT_EXCEEDED", "Cumulative captured amount cannot exceed authorized amount");
        }
        return event;
    }

    /**
     * Validates and creates a refund event.
     *
     * @param event event to validate against the current aggregate
     * @param commandCurrency currency supplied by the caller
     * @return validated refund event
     */
    public PaymentRefunded refund(PaymentRefunded event, String commandCurrency) {
        requireEventIdentity(event);
        requireStatus(PaymentStatus.CAPTURED, PaymentStatus.PARTIALLY_REFUNDED, "refund");
        requireCurrencyMatch(commandCurrency);
        requirePositiveMoney(event.refundedAmount(), "refund");
        requireText(event.refundRef(), "refundRef");
        requireText(event.reason(), "reason");
        final BigDecimal resultingAmount = refundedAmount.add(event.refundedAmount());
        if (resultingAmount.compareTo(capturedAmount) > 0) {
            throw invariant("REFUND_LIMIT_EXCEEDED", "Cumulative refunded amount cannot exceed captured amount");
        }
        return event;
    }

    /**
     * Validates and creates a cancellation event.
     *
     * @param event event to validate against the current aggregate
     * @return validated cancellation event
     */
    public PaymentCancelled cancel(PaymentCancelled event) {
        requireEventIdentity(event);
        requireStatus(PaymentStatus.INITIATED, PaymentStatus.AUTHORIZED, "cancel");
        if (captureStarted) {
            throw invariant("INVALID_PAYMENT_STATE", "Cannot cancel a payment after capture has started");
        }
        requireText(event.reason(), "reason");
        return event;
    }

    /**
     * Returns the payment identifier.
     *
     * @return payment identifier
     */
    public UUID paymentId() {
        return paymentId;
    }

    /**
     * Returns the source order identifier.
     *
     * @return order identifier
     */
    public String orderId() {
        return orderId;
    }

    /**
     * Returns the current lifecycle status.
     *
     * @return payment status
     */
    public PaymentStatus status() {
        return status;
    }

    /**
     * Returns the initiated payment amount.
     *
     * @return initiated amount
     */
    public BigDecimal initiatedAmount() {
        return initiatedAmount;
    }

    /**
     * Returns the payment currency.
     *
     * @return three-letter currency
     */
    public String currency() {
        return currency;
    }

    /**
     * Returns cumulative authorized amount.
     *
     * @return authorized amount
     */
    public BigDecimal authorizedAmount() {
        return authorizedAmount;
    }

    /**
     * Returns cumulative captured amount.
     *
     * @return captured amount
     */
    public BigDecimal capturedAmount() {
        return capturedAmount;
    }

    /**
     * Returns cumulative refunded amount.
     *
     * @return refunded amount
     */
    public BigDecimal refundedAmount() {
        return refundedAmount;
    }

    /**
     * Returns the authorization expiration time.
     *
     * @return authorization expiration or {@code null}
     */
    public Instant authorizationExpiresAt() {
        return authorizationExpiresAt;
    }

    /**
     * Returns the initiation idempotency key.
     *
     * @return idempotency key
     */
    public String idempotencyKey() {
        return idempotencyKey;
    }

    /**
     * Returns the last applied aggregate version.
     *
     * @return aggregate version
     */
    public long version() {
        return version;
    }

    private void apply(PaymentEvent event) {
        if (event == null) {
            throw invariant("NULL_EVENT", "Payment event cannot be null");
        }
        if (paymentId == null && !(event instanceof PaymentInitiated)) {
            throw invariant("EVENT_STREAM_MUST_START_WITH_INITIATION",
                    "The first payment event must be PaymentInitiated");
        }
        if (paymentId != null && !paymentId.equals(event.paymentId())) {
            throw invariant("EVENT_PAYMENT_MISMATCH", "Event paymentId does not match the aggregate");
        }

        switch (event) {
            case PaymentInitiated initiated -> apply(initiated);
            case PaymentAuthorized authorized -> apply(authorized);
            case PaymentAuthorizationFailed failed -> apply(failed);
            case PaymentCaptured captured -> apply(captured);
            case PaymentRefunded refunded -> apply(refunded);
            case PaymentCancelled cancelled -> apply(cancelled);
        }
        version++;
    }

    private void apply(PaymentInitiated event) {
        if (paymentId != null) {
            throw invariant("DUPLICATE_INITIATION", "Payment can be initiated only once");
        }
        requirePresent(event.eventId(), "eventId");
        requirePresent(event.paymentId(), "paymentId");
        requirePresent(event.occurredAt(), "occurredAt");
        requireText(event.orderId(), "orderId");
        requirePositiveMoney(event.amount(), "initiation");
        requireCurrency(event.currency());
        requireText(event.idempotencyKey(), "idempotencyKey");
        paymentId = event.paymentId();
        orderId = event.orderId();
        initiatedAmount = normalizedMoney(event.amount());
        currency = event.currency();
        idempotencyKey = event.idempotencyKey();
        status = PaymentStatus.INITIATED;
    }

    private void apply(PaymentAuthorized event) {
        authorize(event, currency);
        authorizedAmount = normalizedMoney(event.authorizedAmount());
        authorizationExpiresAt = event.expiresAt();
        status = PaymentStatus.AUTHORIZED;
    }

    private void apply(PaymentAuthorizationFailed event) {
        failAuthorization(event, currency);
        status = PaymentStatus.AUTHORIZATION_FAILED;
    }

    private void apply(PaymentCaptured event) {
        capture(event, currency);
        capturedAmount = capturedAmount.add(normalizedMoney(event.capturedAmount()));
        captureStarted = true;
        status = capturedAmount.compareTo(authorizedAmount) == 0
                ? PaymentStatus.CAPTURED
                : PaymentStatus.AUTHORIZED;
    }

    private void apply(PaymentRefunded event) {
        refund(event, currency);
        refundedAmount = refundedAmount.add(normalizedMoney(event.refundedAmount()));
        status = refundedAmount.compareTo(capturedAmount) == 0
                ? PaymentStatus.REFUNDED
                : PaymentStatus.PARTIALLY_REFUNDED;
    }

    private void apply(PaymentCancelled event) {
        cancel(event);
        status = PaymentStatus.CANCELLED;
    }

    private void requireEventIdentity(PaymentEvent event) {
        requirePresent(event, "event");
        requirePresent(event.eventId(), "eventId");
        requirePresent(event.paymentId(), "paymentId");
        requirePresent(event.occurredAt(), "occurredAt");
        if (!paymentId.equals(event.paymentId())) {
            throw invariant("EVENT_PAYMENT_MISMATCH", "Event paymentId does not match the aggregate");
        }
    }

    private void requireCurrencyMatch(String commandCurrency) {
        requireCurrency(commandCurrency);
        if (!currency.equals(commandCurrency)) {
            throw invariant("CURRENCY_MISMATCH", "Currency must match the initiated payment currency");
        }
    }

    private void requireStatus(PaymentStatus expected, String action) {
        requireStatus(expected, null, action);
    }

    private void requireStatus(PaymentStatus first, PaymentStatus second, String action) {
        if (status != first && status != second) {
            throw invariant("INVALID_PAYMENT_STATE",
                    "Cannot " + action + " payment while status is " + status);
        }
    }

    private static void requireCurrency(String value) {
        requireText(value, "currency");
        if (!CURRENCY_PATTERN.matcher(value).matches()) {
            throw invariant("INVALID_CURRENCY", "Currency must contain exactly three uppercase letters");
        }
    }

    private static void requirePositiveMoney(BigDecimal amount, String operation) {
        requirePresent(amount, operation + " amount");
        if (amount.signum() <= 0) {
            throw invariant("NON_POSITIVE_AMOUNT", operation + " amount must be positive");
        }
        final int integerDigits = amount.precision() - amount.scale();
        if (amount.scale() > MONETARY_SCALE || integerDigits > MAX_MONETARY_PRECISION - MONETARY_SCALE) {
            throw invariant("INVALID_AMOUNT_PRECISION",
                    operation + " amount must fit NUMERIC(19,2)");
        }
    }

    private static BigDecimal normalizedMoney(BigDecimal amount) {
        return amount.setScale(MONETARY_SCALE, RoundingMode.UNNECESSARY);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw invariant("MISSING_" + field.toUpperCase(), field + " must not be blank");
        }
    }

    private static void requirePresent(Object value, String field) {
        if (value == null) {
            throw invariant("MISSING_" + field.toUpperCase(), field + " must not be null");
        }
    }

    private static DomainInvariantException invariant(String code, String message) {
        return new DomainInvariantException(code, message);
    }
}
