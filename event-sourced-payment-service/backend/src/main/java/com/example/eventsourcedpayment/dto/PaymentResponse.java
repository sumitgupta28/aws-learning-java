package com.example.eventsourcedpayment.dto;

import com.example.eventsourcedpayment.model.PaymentIntent;
import com.example.eventsourcedpayment.model.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * Represents the rehydrated command-side payment state.
 *
 * @param paymentId payment identifier
 * @param orderId source order identifier
 * @param status current state
 * @param initiatedAmount initiated amount
 * @param authorizedAmount cumulative authorized amount
 * @param capturedAmount cumulative captured amount
 * @param refundedAmount cumulative refunded amount
 * @param currency payment currency
 * @param authorizationExpiresAt authorization expiry
 * @param version current aggregate version
 */
public record PaymentResponse(
        UUID paymentId,
        String orderId,
        PaymentStatus status,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal initiatedAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal authorizedAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal capturedAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal refundedAmount,
        String currency,
        Instant authorizationExpiresAt,
        long version
) {

    /**
     * Maps an aggregate to an API response.
     *
     * @param payment rehydrated payment
     * @return response DTO
     */
    public static PaymentResponse from(PaymentIntent payment) {
        return new PaymentResponse(
                payment.paymentId(),
                payment.orderId(),
                payment.status(),
                payment.initiatedAmount(),
                payment.authorizedAmount(),
                payment.capturedAmount(),
                payment.refundedAmount(),
                payment.currency(),
                payment.authorizationExpiresAt(),
                payment.version());
    }
}
