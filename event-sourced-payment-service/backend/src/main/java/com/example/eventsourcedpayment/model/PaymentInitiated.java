package com.example.eventsourcedpayment.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * Records creation of a payment intent.
 *
 * @param eventId unique event identifier
 * @param paymentId payment aggregate identifier
 * @param orderId source order identifier
 * @param amount requested payment amount
 * @param currency three-letter payment currency
 * @param idempotencyKey initiation idempotency key
 * @param occurredAt event timestamp
 */
public record PaymentInitiated(
        UUID eventId,
        UUID paymentId,
        String orderId,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        String currency,
        String idempotencyKey,
        Instant occurredAt
) implements PaymentEvent {
}
