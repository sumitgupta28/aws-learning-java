package com.example.eventsourcedpayment.dto;

import com.example.eventsourcedpayment.model.PaymentEvent;
import com.example.eventsourcedpayment.repository.StoredPaymentEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable event-store envelope returned for inspection.
 *
 * @param globalPosition global log position
 * @param aggregateVersion aggregate event version
 * @param eventId event identifier
 * @param eventType stable event type
 * @param occurredAt event timestamp
 * @param payload typed event payload
 */
public record PaymentEventResponse(
        long globalPosition,
        long aggregateVersion,
        UUID eventId,
        String eventType,
        Instant occurredAt,
        PaymentEvent payload
) {

    /**
     * Maps a stored event.
     *
     * @param row stored event envelope
     * @return response DTO
     */
    public static PaymentEventResponse from(StoredPaymentEvent row) {
        return new PaymentEventResponse(
                row.globalPosition(),
                row.aggregateVersion(),
                row.event().eventId(),
                row.event().getClass().getSimpleName(),
                row.event().occurredAt(),
                row.event());
    }
}
