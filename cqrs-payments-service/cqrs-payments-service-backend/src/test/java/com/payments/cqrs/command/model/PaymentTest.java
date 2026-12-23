package com.payments.cqrs.command.model;

import com.payments.cqrs.command.exceptions.PaymentInvariantException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentTest {

    private static final Instant NOW = Instant.parse("2026-12-23T16:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void rejectsNonPositiveAuthorizationAmount() {
        assertThatThrownBy(() -> authorized(0))
                .isInstanceOf(PaymentInvariantException.class)
                .hasMessageContaining("greater than zero");
    }

    @Test
    void capturesFullAuthorizedAmount() {
        final Payment authorized = authorized(12_500);

        final Payment captured = authorized.capture(CLOCK.instant());

        assertThat(captured.status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(captured.capturedCents()).isEqualTo(12_500);
        assertThat(captured.refundedCents()).isZero();
        assertThat(captured.version()).isEqualTo(2);
    }

    @Test
    void rejectsCapturingANonAuthorizedPayment() {
        final Payment cancelled = authorized(12_500).cancel(CLOCK.instant());

        assertThatThrownBy(() -> cancelled.capture(CLOCK.instant()))
                .isInstanceOf(PaymentInvariantException.class)
                .hasMessageContaining("Cannot capture");
    }

    @Test
    void supportsPartialAndFinalRefunds() {
        final Payment captured = authorized(12_500).capture(CLOCK.instant());

        final Payment partiallyRefunded = captured.refund(2_500, CLOCK.instant());
        final Payment refunded = partiallyRefunded.refund(10_000, CLOCK.instant());

        assertThat(partiallyRefunded.status()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(partiallyRefunded.refundedCents()).isEqualTo(2_500);
        assertThat(refunded.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(refunded.refundedCents()).isEqualTo(12_500);
        assertThat(refunded.version()).isEqualTo(4);
    }

    @Test
    void rejectsRefundAboveCapturedAmount() {
        final Payment captured = authorized(12_500).capture(CLOCK.instant());

        assertThatThrownBy(() -> captured.refund(12_501, CLOCK.instant()))
                .isInstanceOf(PaymentInvariantException.class)
                .hasMessageContaining("cannot exceed captured amount");
    }

    @Test
    void rejectsRefundingAuthorizedPayment() {
        assertThatThrownBy(() -> authorized(12_500).refund(1, CLOCK.instant()))
                .isInstanceOf(PaymentInvariantException.class)
                .hasMessageContaining("Cannot refund");
    }

    @Test
    void cancelsOnlyAnUncapturedAuthorizedPayment() {
        final Payment captured = authorized(12_500).capture(CLOCK.instant());

        final Payment cancelled = authorized(12_500).cancel(CLOCK.instant());

        assertThat(cancelled.status()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(cancelled.version()).isEqualTo(2);
        assertThatThrownBy(() -> captured.cancel(CLOCK.instant()))
                .isInstanceOf(PaymentInvariantException.class)
                .hasMessageContaining("Cannot cancel");
    }

    @Test
    void matchesCreationPayloadForIdempotency() {
        final Payment payment = authorized(12_500);

        assertThat(payment.matchesAuthorization(
                "merchant-42",
                "order-1001",
                12_500,
                "USD")).isTrue();
        assertThat(payment.matchesAuthorization(
                "merchant-42",
                "order-1001",
                15_000,
                "USD")).isFalse();
    }

    private Payment authorized(long amountCents) {
        return Payment.authorize(
                "merchant-42",
                "order-1001",
                "merchant-42:order-1001",
                amountCents,
                "USD",
                NOW);
    }
}
