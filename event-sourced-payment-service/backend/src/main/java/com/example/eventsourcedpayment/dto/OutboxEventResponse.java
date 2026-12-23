package com.example.eventsourcedpayment.dto;

import com.example.eventsourcedpayment.model.OutboxStatus;
import com.example.eventsourcedpayment.repository.OutboxEventRow;

import java.time.Instant;
import java.util.UUID;

/**
 * Outbox state exposed by the admin API.
 *
 * @param outboxId outbox row identifier
 * @param eventId event identifier
 * @param aggregateId aggregate identifier
 * @param eventType event type
 * @param status delivery status
 * @param retryCount failed-attempt count
 * @param nextAttemptAt next eligible attempt
 * @param lastError latest error
 * @param publishedAt publication timestamp
 * @param createdAt creation timestamp
 */
public record OutboxEventResponse(
        UUID outboxId,
        UUID eventId,
        UUID aggregateId,
        String eventType,
        OutboxStatus status,
        int retryCount,
        Instant nextAttemptAt,
        String lastError,
        Instant publishedAt,
        Instant createdAt
) {

    /**
     * Maps an outbox persistence row.
     *
     * @param row repository row
     * @return response DTO
     */
    public static OutboxEventResponse from(OutboxEventRow row) {
        return new OutboxEventResponse(
                row.outboxId(),
                row.eventId(),
                row.aggregateId(),
                row.eventType(),
                row.status(),
                row.retryCount(),
                row.nextAttemptAt(),
                row.lastError(),
                row.publishedAt(),
                row.createdAt());
    }
}
