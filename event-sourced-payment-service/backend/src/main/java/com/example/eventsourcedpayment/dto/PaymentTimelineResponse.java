package com.example.eventsourcedpayment.dto;

import com.example.eventsourcedpayment.repository.PaymentTimelineRow;

import java.time.Instant;
import java.util.UUID;

/**
 * Human-readable payment audit timeline entry.
 *
 * @param eventId event identifier
 * @param paymentId payment identifier
 * @param sequenceNo aggregate sequence
 * @param eventType event class name
 * @param summary display text
 * @param actorOrRef event actor or provider reference
 * @param occurredAt event timestamp
 */
public record PaymentTimelineResponse(
        UUID eventId,
        UUID paymentId,
        long sequenceNo,
        String eventType,
        String summary,
        String actorOrRef,
        Instant occurredAt
) {

    /**
     * Maps a repository row.
     *
     * @param row timeline row
     * @return response DTO
     */
    public static PaymentTimelineResponse from(PaymentTimelineRow row) {
        return new PaymentTimelineResponse(
                row.eventId(),
                row.paymentId(),
                row.sequenceNo(),
                row.eventType(),
                row.summary(),
                row.actorOrRef(),
                row.occurredAt());
    }
}
