package com.example.eventsourcedpayment.model;

import com.example.eventsourcedpayment.exceptions.DomainInvariantException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentIntentTest {

    private static final Instant NOW = Instant.parse("2026-01-10T10:00:00Z");
    private static final UUID PAYMENT_ID = UUID.randomUUID();

    @Test
    void rehydratesCompletePaymentHistory() {
        final PaymentInitiated initiated = initiated();
        final PaymentAuthorized authorized = authorized(NOW.plusSeconds(1), "60.00");
        final PaymentCaptured captured = captured(NOW.plusSeconds(2), "60.00");
        final PaymentRefunded refunded = refunded(NOW.plusSeconds(3), "20.00");

        final PaymentIntent payment = PaymentIntent.rehydrate(
                List.of(initiated, authorized, captured, refunded));

        assertThat(payment.status()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(payment.authorizedAmount()).isEqualByComparingTo("60.00");
        assertThat(payment.capturedAmount()).isEqualByComparingTo("60.00");
        assertThat(payment.refundedAmount()).isEqualByComparingTo("20.00");
        assertThat(payment.version()).isEqualTo(4);
    }

    @Test
    void rehydratesHistoricalVersion() {
        final PaymentIntent payment = PaymentIntent.rehydrate(
                List.of(initiated(), authorized(NOW.plusSeconds(1), "100.00")));

        assertThat(payment.status()).isEqualTo(PaymentStatus.AUTHORIZED);
        assertThat(payment.version()).isEqualTo(2);
    }

    @Test
    void rejectsAuthorizeAfterInitiatedStateHasAdvanced() {
        final PaymentIntent payment = PaymentIntent.rehydrate(List.of(
                initiated(),
                authorized(NOW.plusSeconds(1), "100.00")));

        assertThatThrownBy(() -> payment.authorize(
                authorized(NOW.plusSeconds(2), "100.00"), "USD"))
                .isInstanceOf(DomainInvariantException.class)
                .hasMessageContaining("Cannot authorize");
    }

    @Test
    void rejectsCaptureAfterAuthorizationExpires() {
        final PaymentIntent payment = PaymentIntent.rehydrate(List.of(
                initiated(),
                authorized(NOW.plusSeconds(1), "100.00")));

        assertThatThrownBy(() -> payment.capture(
                captured(NOW.plusSeconds(3601), "10.00"), "USD"))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("AUTHORIZATION_EXPIRED");
    }

    @Test
    void supportsPartialAndFullCapturesWithinCeiling() {
        final PaymentIntent payment = PaymentIntent.rehydrate(List.of(
                initiated(),
                authorized(NOW.plusSeconds(1), "100.00"),
                captured(NOW.plusSeconds(2), "60.00")));

        assertThat(payment.capture(captured(NOW.plusSeconds(3), "40.00"), "USD"))
                .isNotNull();
    }

    @Test
    void rejectsCaptureAboveAuthorizedAmount() {
        final PaymentIntent payment = PaymentIntent.rehydrate(List.of(
                initiated(),
                authorized(NOW.plusSeconds(1), "100.00"),
                captured(NOW.plusSeconds(2), "60.00")));

        assertThatThrownBy(() -> payment.capture(
                captured(NOW.plusSeconds(3), "40.01"), "USD"))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("CAPTURE_LIMIT_EXCEEDED");
    }

    @Test
    void rejectsRefundAboveCapturedAmount() {
        final PaymentIntent payment = PaymentIntent.rehydrate(List.of(
                initiated(),
                authorized(NOW.plusSeconds(1), "60.00"),
                captured(NOW.plusSeconds(2), "60.00"),
                refunded(NOW.plusSeconds(3), "20.00")));

        assertThatThrownBy(() -> payment.refund(
                refunded(NOW.plusSeconds(4), "40.01"), "USD"))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("REFUND_LIMIT_EXCEEDED");
    }

    @Test
    void derivesRefundedStatusAtExactCapturedCeiling() {
        final PaymentIntent payment = PaymentIntent.rehydrate(List.of(
                initiated(),
                authorized(NOW.plusSeconds(1), "60.00"),
                captured(NOW.plusSeconds(2), "60.00"),
                refunded(NOW.plusSeconds(3), "60.00")));

        assertThat(payment.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.refundedAmount()).isEqualByComparingTo(payment.capturedAmount());
    }

    @Test
    void rejectsCurrencyMismatch() {
        final PaymentIntent payment = PaymentIntent.rehydrate(List.of(
                initiated(),
                authorized(NOW.plusSeconds(1), "100.00")));

        assertThatThrownBy(() -> payment.capture(
                new PaymentCaptured(UUID.randomUUID(), PAYMENT_ID, "capture-1",
                        new BigDecimal("10.00"), NOW.plusSeconds(2)), "EUR"))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("CURRENCY_MISMATCH");
    }

    @Test
    void rejectsCancellationAfterCapture() {
        final PaymentIntent payment = PaymentIntent.rehydrate(List.of(
                initiated(),
                authorized(NOW.plusSeconds(1), "100.00"),
                captured(NOW.plusSeconds(2), "60.00")));

        assertThatThrownBy(() -> payment.cancel(new PaymentCancelled(
                UUID.randomUUID(), PAYMENT_ID, "too late", NOW.plusSeconds(3))))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("INVALID_PAYMENT_STATE");
    }

    @Test
    void rejectsCancellationAfterPartialCapture() {
        final PaymentIntent payment = PaymentIntent.rehydrate(List.of(
                initiated(),
                authorized(NOW.plusSeconds(1), "100.00"),
                captured(NOW.plusSeconds(2), "25.00")));

        assertThatThrownBy(() -> payment.cancel(new PaymentCancelled(
                UUID.randomUUID(), PAYMENT_ID, "too late", NOW.plusSeconds(3))))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("INVALID_PAYMENT_STATE");
    }

    @Test
    void rejectsAuthorizationCurrencyMismatch() {
        final PaymentIntent payment = PaymentIntent.initiate(initiated());

        assertThatThrownBy(() -> payment.authorize(
                authorized(NOW.plusSeconds(1), "100.00"), "EUR"))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("CURRENCY_MISMATCH");
    }

    @Test
    void rejectsAuthorizationDeclineCurrencyMismatch() {
        final PaymentIntent payment = PaymentIntent.initiate(initiated());
        final PaymentAuthorizationFailed failure = new PaymentAuthorizationFailed(
                UUID.randomUUID(), PAYMENT_ID, "DECLINED", "issuer declined", NOW.plusSeconds(1));

        assertThatThrownBy(() -> payment.failAuthorization(failure, "EUR"))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("CURRENCY_MISMATCH");
    }

    @Test
    void allowsOnlyInitiatedPaymentAuthorizationFailure() {
        final PaymentIntent initiated = PaymentIntent.initiate(initiated());
        final PaymentAuthorizationFailed failure = new PaymentAuthorizationFailed(
                UUID.randomUUID(), PAYMENT_ID, "DECLINED", "issuer declined", NOW.plusSeconds(1));

        assertThat(initiated.failAuthorization(failure)).isEqualTo(failure);

        final PaymentIntent failed = PaymentIntent.rehydrate(List.of(initiated(), failure));
        assertThatThrownBy(() -> failed.failAuthorization(new PaymentAuthorizationFailed(
                UUID.randomUUID(), PAYMENT_ID, "DECLINED", "again", NOW.plusSeconds(2))))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("INVALID_PAYMENT_STATE");
    }

    @Test
    void rejectsCaptureAndRefundFromInitiatedState() {
        final PaymentIntent payment = PaymentIntent.initiate(initiated());

        assertThatThrownBy(() -> payment.capture(
                captured(NOW.plusSeconds(1), "10.00"), "USD"))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("INVALID_PAYMENT_STATE");
        assertThatThrownBy(() -> payment.refund(
                refunded(NOW.plusSeconds(1), "10.00"), "USD"))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("INVALID_PAYMENT_STATE");
    }

    @Test
    void rejectsNonPositiveAmountsAndInvalidPrecision() {
        assertThatThrownBy(() -> PaymentIntent.initiate(new PaymentInitiated(
                UUID.randomUUID(), PAYMENT_ID, "order-1", BigDecimal.ZERO,
                "USD", "idempotency-1", NOW)))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("NON_POSITIVE_AMOUNT");

        assertThatThrownBy(() -> PaymentIntent.initiate(new PaymentInitiated(
                UUID.randomUUID(), PAYMENT_ID, "order-1", new BigDecimal("1.001"),
                "USD", "idempotency-1", NOW)))
                .isInstanceOf(DomainInvariantException.class)
                .extracting(exception -> ((DomainInvariantException) exception).code())
                .isEqualTo("INVALID_AMOUNT_PRECISION");
    }

    private static PaymentInitiated initiated() {
        return new PaymentInitiated(
                UUID.randomUUID(),
                PAYMENT_ID,
                "order-1",
                new BigDecimal("100.00"),
                "USD",
                "idempotency-1",
                NOW);
    }

    private static PaymentAuthorized authorized(Instant occurredAt, String amount) {
        return new PaymentAuthorized(
                UUID.randomUUID(),
                PAYMENT_ID,
                "auth-1",
                new BigDecimal(amount),
                NOW.plusSeconds(3600),
                occurredAt);
    }

    private static PaymentCaptured captured(Instant occurredAt, String amount) {
        return new PaymentCaptured(
                UUID.randomUUID(),
                PAYMENT_ID,
                "capture-1",
                new BigDecimal(amount),
                occurredAt);
    }

    private static PaymentRefunded refunded(Instant occurredAt, String amount) {
        return new PaymentRefunded(
                UUID.randomUUID(),
                PAYMENT_ID,
                "refund-1",
                new BigDecimal(amount),
                "customer request",
                occurredAt);
    }
}
