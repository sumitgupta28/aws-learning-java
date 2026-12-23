package com.example.eventsourcedpayment.repository;

import java.time.Instant;
import java.util.UUID;

/**
 * Human-readable projected payment timeline row.
 *
 * @param eventId unique event identifier
 * @param paymentId payment identifier
 * @param sequenceNo aggregate event sequence
 * @param eventType stable event type
 * @param summary human-readable summary
 * @param actorOrRef provider reference or actor
 * @param occurredAt event timestamp
 */
public record PaymentTimelineRow(
        UUID eventId,
        UUID paymentId,
        long sequenceNo,
        String eventType,
        String summary,
        String actorOrRef,
        Instant occurredAt
) {
}
