package com.payments.cqrs.outbox;

import java.time.Instant;
import java.util.UUID;

/**
 * Persisted outbox row claimed for relay delivery.
 *
 * @param id outbox identifier
 * @param aggregateType aggregate discriminator
 * @param aggregateId payment aggregate identifier
 * @param eventType stable event discriminator
 * @param aggregateVersion payment version
 * @param payload serialized full-state event
 * @param retryCount failed attempts
 * @param createdAt initial enqueue timestamp
 */
public record OutboxEventRow(
        UUID id,
        String aggregateType,
        UUID aggregateId,
        String eventType,
        long aggregateVersion,
        String payload,
        int retryCount,
        Instant createdAt) {
}
