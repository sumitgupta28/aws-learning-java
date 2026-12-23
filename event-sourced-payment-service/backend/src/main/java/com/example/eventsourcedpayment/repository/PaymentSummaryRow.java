package com.example.eventsourcedpayment.repository;

import com.example.eventsourcedpayment.model.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * CQRS payment summary persistence row.
 *
 * @param paymentId payment identifier
 * @param orderId source order identifier
 * @param status projected payment status
 * @param currency payment currency
 * @param authorizedAmount cumulative authorization
 * @param capturedAmount cumulative capture
 * @param refundedAmount cumulative refund
 * @param currentVersion aggregate version
 * @param updatedAt latest projection timestamp
 */
public record PaymentSummaryRow(
        UUID paymentId,
        String orderId,
        PaymentStatus status,
        String currency,
        BigDecimal authorizedAmount,
        BigDecimal capturedAmount,
        BigDecimal refundedAmount,
        long currentVersion,
        Instant updatedAt
) {
}
