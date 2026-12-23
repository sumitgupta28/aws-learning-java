package com.example.eventsourcedpayment.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Records cancellation of an initiated or authorized payment.
 *
 * @param eventId unique event identifier
 * @param paymentId payment aggregate identifier
 * @param reason cancellation reason
 * @param occurredAt event timestamp
 */
public record PaymentCancelled(
        UUID eventId,
        UUID paymentId,
        String reason,
        Instant occurredAt
) implements PaymentEvent {
}
