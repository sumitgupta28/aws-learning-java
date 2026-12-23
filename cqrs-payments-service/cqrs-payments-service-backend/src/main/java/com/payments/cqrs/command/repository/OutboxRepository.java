package com.payments.cqrs.command.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.cqrs.command.exceptions.PaymentPersistenceException;
import com.payments.cqrs.command.model.PaymentEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;

/**
 * Writes transactional outbox events for accepted payment commands.
 */
@Repository
public class OutboxRepository {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Creates the outbox repository.
     *
     * @param jdbcTemplate JDBC access to the write model
     * @param objectMapper event JSON serializer
     */
    public OutboxRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Enqueues a pending full-state payment event.
     *
     * @param event accepted payment event
     */
    public void enqueue(PaymentEvent event) {
        final String payload = serialize(event);
        jdbcTemplate.update("""
                        INSERT INTO write_model.outbox_events (
                            id,
                            aggregate_type,
                            aggregate_id,
                            event_type,
                            aggregate_version,
                            payload,
                            status,
                            retry_count,
                            next_attempt_at,
                            created_at
                        )
                        VALUES (?, 'Payment', ?, ?, ?, ?::JSONB, 'PENDING', 0, ?, ?)
                        """,
                event.eventId(),
                event.payment().id(),
                event.eventType(),
                event.payment().version(),
                payload,
                Timestamp.from(event.occurredAt()),
                Timestamp.from(event.occurredAt()));
    }

    private String serialize(PaymentEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new PaymentPersistenceException("Could not serialize payment outbox event", exception);
        }
    }
}
