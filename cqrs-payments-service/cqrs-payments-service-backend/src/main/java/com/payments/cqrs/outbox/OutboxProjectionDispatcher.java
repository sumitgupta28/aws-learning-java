package com.payments.cqrs.outbox;

import com.payments.cqrs.query.projector.PaymentEventProjector;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Projects and acknowledges one outbox event inside a savepoint.
 */
@Service
public class OutboxProjectionDispatcher {

    private final PaymentEventProjector projector;
    private final OutboxRelayRepository outboxRepository;

    /**
     * Creates the projection dispatcher.
     *
     * @param projector idempotent payment projector
     * @param outboxRepository relay-side outbox repository
     */
    public OutboxProjectionDispatcher(
            PaymentEventProjector projector,
            OutboxRelayRepository outboxRepository) {
        this.projector = projector;
        this.outboxRepository = outboxRepository;
    }

    /**
     * Projects and marks one event as published atomically.
     *
     * @param row locked outbox row
     * @param now dispatch timestamp
     * @return {@code true} when the version advanced the projection
     */
    @Transactional(propagation = Propagation.NESTED)
    public boolean dispatch(OutboxEventRow row, Instant now) {
        final boolean advanced = projector.project(
                row.eventType(),
                row.aggregateVersion(),
                row.payload(),
                now);
        outboxRepository.markPublished(row.id(), now);
        return advanced;
    }
}
