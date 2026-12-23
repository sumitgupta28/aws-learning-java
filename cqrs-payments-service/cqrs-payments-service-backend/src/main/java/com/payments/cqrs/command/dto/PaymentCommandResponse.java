package com.payments.cqrs.command.dto;

import com.payments.cqrs.command.model.Payment;
import com.payments.cqrs.command.model.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/**
 * Confirms acceptance of a payment command.
 *
 * @param paymentId payment identifier
 * @param version accepted aggregate version
 * @param status accepted lifecycle status
 * @param acceptedAt command acceptance timestamp
 */
public record PaymentCommandResponse(
        UUID paymentId,
        long version,
        @Schema(example = "CAPTURED") PaymentStatus status,
        Instant acceptedAt) {

    /**
     * Maps command-side payment state to an accepted response.
     *
     * @param payment accepted payment
     * @return command response
     */
    public static PaymentCommandResponse from(Payment payment) {
        return new PaymentCommandResponse(
                payment.id(),
                payment.version(),
                payment.status(),
                payment.updatedAt());
    }
}
