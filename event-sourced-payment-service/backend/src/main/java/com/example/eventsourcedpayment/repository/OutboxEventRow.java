package com.example.eventsourcedpayment.repository;

import com.example.eventsourcedpayment.model.OutboxStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Persistence model returned for outbox inspection and relay processing.
 *
 * @param outboxId outbox row identifier
 * @param eventId downstream idempotency key
 * @param aggregateId aggregate identifier
 * @param eventType stable event type
 * @param payload serialized event payload
 * @param status delivery state
 * @param retryCount number of failed delivery attempts
 * @param nextAttemptAt next eligible delivery time
 * @param publishedAt successful publication time
 * @param lastError latest failure description
 * @param createdAt original enqueue time
 */
public record OutboxEventRow(
        UUID outboxId,
        UUID eventId,
        UUID aggregateId,
        String eventType,
        String payload,
        OutboxStatus status,
        int retryCount,
        Instant nextAttemptAt,
        Instant publishedAt,
        String lastError,
        Instant createdAt
) {
}
