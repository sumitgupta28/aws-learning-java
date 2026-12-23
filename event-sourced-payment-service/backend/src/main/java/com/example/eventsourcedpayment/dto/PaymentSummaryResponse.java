package com.example.eventsourcedpayment.dto;

import com.example.eventsourcedpayment.model.PaymentStatus;
import com.example.eventsourcedpayment.repository.PaymentSummaryRow;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * API representation of a projected payment summary.
 *
 * @param paymentId payment identifier
 * @param orderId source order identifier
 * @param status projected payment status
 * @param currency payment currency
 * @param authorizedAmount cumulative authorized amount
 * @param capturedAmount cumulative captured amount
 * @param refundedAmount cumulative refunded amount
 * @param currentVersion aggregate version
 * @param updatedAt projection timestamp
 */
public record PaymentSummaryResponse(
        UUID paymentId,
        String orderId,
        PaymentStatus status,
        String currency,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal authorizedAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal capturedAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal refundedAmount,
        long currentVersion,
        Instant updatedAt
) {

    /**
     * Maps a repository summary to an API response.
     *
     * @param row repository row
     * @return response DTO
     */
    public static PaymentSummaryResponse from(PaymentSummaryRow row) {
        return new PaymentSummaryResponse(
                row.paymentId(),
                row.orderId(),
                row.status(),
                row.currency(),
                row.authorizedAmount(),
                row.capturedAmount(),
                row.refundedAmount(),
                row.currentVersion(),
                row.updatedAt());
    }
}
