package com.payments.cqrs.query.dto;

import com.payments.cqrs.query.model.PaymentSummary;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/**
 * API representation of projected payment state.
 *
 * @param paymentId payment identifier
 * @param merchantId merchant identifier
 * @param orderId source order identifier
 * @param amountCents authorized amount
 * @param capturedCents captured amount
 * @param refundedCents refunded amount
 * @param netSettledCents captured amount minus refunded amount
 * @param currency three-letter currency
 * @param status projected lifecycle status
 * @param lastEventType most recently accepted event
 * @param lastVersion most recently accepted version
 * @param createdAt original creation timestamp
 * @param updatedAt domain update timestamp
 * @param projectedAt projection timestamp
 */
public record PaymentSummaryResponse(
        UUID paymentId,
        String merchantId,
        String orderId,
        @Schema(example = "12500") long amountCents,
        long capturedCents,
        long refundedCents,
        long netSettledCents,
        String currency,
        @Schema(example = "CAPTURED") String status,
        String lastEventType,
        long lastVersion,
        Instant createdAt,
        Instant updatedAt,
        Instant projectedAt) {

    /**
     * Maps projected persistence data to an API record.
     *
     * @param summary projected payment
     * @return API response
     */
    public static PaymentSummaryResponse from(PaymentSummary summary) {
        return new PaymentSummaryResponse(
                summary.paymentId(),
                summary.merchantId(),
                summary.orderId(),
                summary.amountCents(),
                summary.capturedCents(),
                summary.refundedCents(),
                summary.netSettledCents(),
                summary.currency(),
                summary.status(),
                summary.lastEventType(),
                summary.lastVersion(),
                summary.createdAt(),
                summary.updatedAt(),
                summary.projectedAt());
    }
}
