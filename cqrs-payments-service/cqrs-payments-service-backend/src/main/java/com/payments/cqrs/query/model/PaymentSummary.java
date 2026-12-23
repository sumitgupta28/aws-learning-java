package com.payments.cqrs.query.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable projected payment state read from the CQRS view.
 *
 * @param paymentId payment identifier
 * @param merchantId merchant identifier
 * @param orderId source order identifier
 * @param amountCents authorized amount
 * @param capturedCents captured amount
 * @param refundedCents refunded amount
 * @param netSettledCents captured amount minus refunded amount
 * @param currency payment currency
 * @param status projected payment status
 * @param lastEventType last accepted event type
 * @param lastVersion last accepted aggregate version
 * @param createdAt original creation timestamp
 * @param updatedAt last domain update timestamp
 * @param projectedAt projection timestamp
 */
public record PaymentSummary(
        UUID paymentId,
        String merchantId,
        String orderId,
        long amountCents,
        long capturedCents,
        long refundedCents,
        long netSettledCents,
        String currency,
        String status,
        String lastEventType,
        long lastVersion,
        Instant createdAt,
        Instant updatedAt,
        Instant projectedAt) {
}
