package com.payments.cqrs.command.model;

import com.payments.cqrs.command.exceptions.PaymentInvariantException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Immutable command-side payment state and lifecycle transitions.
 *
 * @param id payment identifier
 * @param merchantId merchant identifier
 * @param orderId source order identifier
 * @param idempotencyKey durable creation idempotency key
 * @param amountCents authorized amount in minor units
 * @param capturedCents cumulative captured amount in minor units
 * @param refundedCents cumulative refunded amount in minor units
 * @param currency three-letter uppercase currency
 * @param status current lifecycle status
 * @param version optimistic aggregate version
 * @param createdAt creation timestamp
 * @param updatedAt last command timestamp
 */
public record Payment(
        UUID id,
        String merchantId,
        String orderId,
        String idempotencyKey,
        long amountCents,
        long capturedCents,
        long refundedCents,
        String currency,
        PaymentStatus status,
        long version,
        Instant createdAt,
        Instant updatedAt) {

    private static final Pattern CURRENCY_PATTERN = Pattern.compile("[A-Z]{3}");

    /**
     * Validates persisted and newly constructed payment invariants.
     */
    public Payment {
        requirePresent(id, "id");
        requireText(merchantId, "merchantId");
        requireText(orderId, "orderId");
        requireText(idempotencyKey, "idempotencyKey");
        requireText(currency, "currency");
        requirePresent(status, "status");
        requirePresent(createdAt, "createdAt");
        requirePresent(updatedAt, "updatedAt");
        if (amountCents <= 0) {
            throw invariant("NON_POSITIVE_AMOUNT", "Amount cents must be greater than zero");
        }
        if (capturedCents < 0 || capturedCents > amountCents) {
            throw invariant("INVALID_CAPTURED_AMOUNT",
                    "Captured cents must be between zero and the authorized amount");
        }
        if (refundedCents < 0 || refundedCents > capturedCents) {
            throw invariant("INVALID_REFUNDED_AMOUNT",
                    "Refunded cents must be between zero and the captured amount");
        }
        if (!CURRENCY_PATTERN.matcher(currency).matches()) {
            throw invariant("INVALID_CURRENCY", "Currency must contain exactly three uppercase letters");
        }
        if (version <= 0) {
            throw invariant("INVALID_VERSION", "Payment version must be greater than zero");
        }
    }

    /**
     * Creates a newly authorized payment at version one.
     *
     * @param merchantId merchant identifier
     * @param orderId source order identifier
     * @param idempotencyKey creation idempotency key
     * @param amountCents authorized amount in minor units
     * @param currency three-letter uppercase currency
     * @param now creation timestamp
     * @return authorized payment
     */
    public static Payment authorize(
            String merchantId,
            String orderId,
            String idempotencyKey,
            long amountCents,
            String currency,
            Instant now) {
        requirePresent(now, "now");
        return new Payment(
                UUID.randomUUID(),
                merchantId,
                orderId,
                idempotencyKey,
                amountCents,
                0,
                0,
                currency,
                PaymentStatus.AUTHORIZED,
                1,
                now,
                now);
    }

    /**
     * Checks whether immutable authorization data matches this payment.
     *
     * @param merchantId merchant identifier
     * @param orderId source order identifier
     * @param amountCents authorized amount
     * @param currency payment currency
     * @return {@code true} when the idempotent request matches
     */
    public boolean matchesAuthorization(
            String merchantId,
            String orderId,
            long amountCents,
            String currency) {
        return this.merchantId.equals(merchantId)
                && this.orderId.equals(orderId)
                && this.amountCents == amountCents
                && this.currency.equals(currency);
    }

    /**
     * Captures the full authorized amount.
     *
     * @param now command timestamp
     * @return captured payment at the next version
     */
    public Payment capture(Instant now) {
        requirePresent(now, "now");
        requireStatus(PaymentStatus.AUTHORIZED, "capture");
        return copyWith(
                amountCents,
                refundedCents,
                PaymentStatus.CAPTURED,
                nextVersion(),
                now);
    }

    /**
     * Refunds part or all captured funds.
     *
     * @param refundCents amount refunded by this command
     * @param now command timestamp
     * @return refunded payment at the next version
     */
    public Payment refund(long refundCents, Instant now) {
        requirePresent(now, "now");
        if (refundCents <= 0) {
            throw invariant("NON_POSITIVE_REFUND", "Refund cents must be greater than zero");
        }
        if (status != PaymentStatus.CAPTURED && status != PaymentStatus.PARTIALLY_REFUNDED) {
            throw invariant("INVALID_PAYMENT_STATE",
                    "Cannot refund payment while status is " + status);
        }
        final long updatedRefundedCents;
        try {
            updatedRefundedCents = Math.addExact(refundedCents, refundCents);
        } catch (ArithmeticException exception) {
            throw invariant("REFUND_AMOUNT_OVERFLOW", "Cumulative refund amount overflowed");
        }
        if (updatedRefundedCents > capturedCents) {
            throw invariant("REFUND_LIMIT_EXCEEDED",
                    "Cumulative refunded amount cannot exceed captured amount");
        }
        final PaymentStatus updatedStatus = updatedRefundedCents == capturedCents
                ? PaymentStatus.REFUNDED
                : PaymentStatus.PARTIALLY_REFUNDED;
        return copyWith(
                capturedCents,
                updatedRefundedCents,
                updatedStatus,
                nextVersion(),
                now);
    }

    /**
     * Cancels an authorized, uncaptured payment.
     *
     * @param now command timestamp
     * @return cancelled payment at the next version
     */
    public Payment cancel(Instant now) {
        requirePresent(now, "now");
        requireStatus(PaymentStatus.AUTHORIZED, "cancel");
        if (capturedCents != 0) {
            throw invariant("INVALID_PAYMENT_STATE", "Cannot cancel a payment after capture");
        }
        return copyWith(
                capturedCents,
                refundedCents,
                PaymentStatus.CANCELLED,
                nextVersion(),
                now);
    }

    private Payment copyWith(
            long newCapturedCents,
            long newRefundedCents,
            PaymentStatus newStatus,
            long newVersion,
            Instant newUpdatedAt) {
        return new Payment(
                id,
                merchantId,
                orderId,
                idempotencyKey,
                amountCents,
                newCapturedCents,
                newRefundedCents,
                currency,
                newStatus,
                newVersion,
                createdAt,
                newUpdatedAt);
    }

    private long nextVersion() {
        try {
            return Math.incrementExact(version);
        } catch (ArithmeticException exception) {
            throw invariant("VERSION_OVERFLOW", "Payment version overflowed");
        }
    }

    private void requireStatus(PaymentStatus expected, String operation) {
        if (status != expected) {
            throw invariant("INVALID_PAYMENT_STATE",
                    "Cannot " + operation + " payment while status is " + status);
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw invariant("MISSING_" + field.toUpperCase(), field + " must not be blank");
        }
    }

    private static void requirePresent(Object value, String field) {
        if (Objects.isNull(value)) {
            throw invariant("MISSING_" + field.toUpperCase(), field + " must not be null");
        }
    }

    private static PaymentInvariantException invariant(String code, String message) {
        return new PaymentInvariantException(code, message);
    }
}
