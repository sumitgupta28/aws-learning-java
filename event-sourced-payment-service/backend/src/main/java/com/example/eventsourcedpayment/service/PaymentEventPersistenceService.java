package com.example.eventsourcedpayment.service;

import com.example.eventsourcedpayment.model.PaymentEvent;
import com.example.eventsourcedpayment.repository.OutboxRepository;
import com.example.eventsourcedpayment.repository.PostgresEventStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists a payment event and its outbox row in one transaction.
 */
@Service
@Transactional(readOnly = true)
public class PaymentEventPersistenceService {

    private final PostgresEventStore eventStore;
    private final OutboxRepository outboxRepository;

    /**
     * Creates the persistence service.
     *
     * @param eventStore immutable event store
     * @param outboxRepository transactional outbox repository
     */
    public PaymentEventPersistenceService(
            PostgresEventStore eventStore,
            OutboxRepository outboxRepository) {
        this.eventStore = eventStore;
        this.outboxRepository = outboxRepository;
    }

    /**
     * Atomically appends an event and enqueues the matching outbox row.
     *
     * @param event domain event
     * @param aggregateVersion next aggregate version
     */
    @Transactional
    public void append(PaymentEvent event, long aggregateVersion) {
        eventStore.append(event, aggregateVersion);
        outboxRepository.enqueue(event, event.occurredAt());
    }
}
