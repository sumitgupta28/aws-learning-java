package com.example.eventsourcedpayment.repository;

import com.example.eventsourcedpayment.exceptions.PersistenceException;
import com.example.eventsourcedpayment.model.OutboxStatus;
import com.example.eventsourcedpayment.model.PaymentEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Inserts transactional outbox rows associated with payment events.
 */
@Repository
public class OutboxRepository {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Creates the outbox repository.
     *
     * @param jdbcTemplate JDBC access for outbox rows
     * @param objectMapper JSON serializer for outbox payloads
     */
    public OutboxRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Enqueues a domain event for asynchronous publication.
     *
     * @param event domain event
     * @param now transaction timestamp
     */
    public void enqueue(PaymentEvent event, Instant now) {
        final String payload;
        try {
            payload = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new PersistenceException("Could not serialize outbox payload", exception);
        }

        jdbcTemplate.update("""
                        INSERT INTO outbox_events (
                            outbox_id,
                            event_id,
                            aggregate_id,
                            event_type,
                            payload,
                            status,
                            retry_count,
                            next_attempt_at,
                            created_at
                        )
                        VALUES (?, ?, ?, ?, ?::JSONB, 'PENDING', 0, ?, ?)
                        """,
                UUID.randomUUID(),
                event.eventId(),
                event.paymentId(),
                event.getClass().getSimpleName(),
                payload,
                Timestamp.from(now),
                Timestamp.from(now));
    }

    /**
     * Locks and returns due pending rows without blocking competing relay workers.
     *
     * @param limit maximum rows to claim
     * @param now current relay time
     * @return locked due outbox rows
     */
    public List<OutboxEventRow> claimDue(int limit, Instant now) {
        return jdbcTemplate.query("""
                        SELECT outbox_id,
                               event_id,
                               aggregate_id,
                               event_type,
                               payload::TEXT,
                               status,
                               retry_count,
                               next_attempt_at,
                               published_at,
                               last_error,
                               created_at
                        FROM outbox_events
                        WHERE status = 'PENDING'
                          AND next_attempt_at <= ?
                        ORDER BY created_at, outbox_id
                        FOR UPDATE SKIP LOCKED
                        LIMIT ?
                        """,
                (resultSet, rowNumber) -> new OutboxEventRow(
                        UUID.fromString(resultSet.getString("outbox_id")),
                        UUID.fromString(resultSet.getString("event_id")),
                        UUID.fromString(resultSet.getString("aggregate_id")),
                        resultSet.getString("event_type"),
                        resultSet.getString("payload"),
                        OutboxStatus.valueOf(resultSet.getString("status")),
                        resultSet.getInt("retry_count"),
                        resultSet.getTimestamp("next_attempt_at").toInstant(),
                        resultSet.getTimestamp("published_at") == null
                                ? null
                                : resultSet.getTimestamp("published_at").toInstant(),
                        resultSet.getString("last_error"),
                        resultSet.getTimestamp("created_at").toInstant()),
                Timestamp.from(now),
                limit);
    }

    /**
     * Marks an outbox row as successfully published.
     *
     * @param outboxId outbox identifier
     * @param publishedAt publication timestamp
     */
    public void markPublished(UUID outboxId, Instant publishedAt) {
        jdbcTemplate.update("""
                        UPDATE outbox_events
                        SET status = 'PUBLISHED',
                            published_at = ?,
                            last_error = NULL
                        WHERE outbox_id = ?
                        """,
                Timestamp.from(publishedAt),
                outboxId);
    }

    /**
     * Records a delivery failure and schedules another attempt or terminal failure.
     *
     * @param outboxId outbox identifier
     * @param retryCount updated failed-attempt count
     * @param nextAttemptAt next attempt time
     * @param status resulting status
     * @param lastError failure description
     */
    public void markFailure(
            UUID outboxId,
            int retryCount,
            Instant nextAttemptAt,
            OutboxStatus status,
            String lastError) {
        jdbcTemplate.update("""
                        UPDATE outbox_events
                        SET retry_count = ?,
                            next_attempt_at = ?,
                            status = ?,
                            last_error = ?
                        WHERE outbox_id = ?
                        """,
                retryCount,
                Timestamp.from(nextAttemptAt),
                status.name(),
                lastError,
                outboxId);
    }

    /**
     * Lists outbox rows, optionally filtered by status.
     *
     * @param status optional status filter
     * @return newest rows first
     */
    public List<OutboxEventRow> findAll(OutboxStatus status) {
        final String statusPredicate = status == null ? "" : "WHERE status = ?";
        final List<Object> parameters = status == null ? List.of() : List.of(status.name());
        return jdbcTemplate.query("""
                        SELECT outbox_id,
                               event_id,
                               aggregate_id,
                               event_type,
                               payload::TEXT,
                               status,
                               retry_count,
                               next_attempt_at,
                               published_at,
                               last_error,
                               created_at
                        FROM outbox_events
                        %s
                        ORDER BY created_at DESC
                        """.formatted(statusPredicate),
                (resultSet, rowNumber) -> new OutboxEventRow(
                        UUID.fromString(resultSet.getString("outbox_id")),
                        UUID.fromString(resultSet.getString("event_id")),
                        UUID.fromString(resultSet.getString("aggregate_id")),
                        resultSet.getString("event_type"),
                        resultSet.getString("payload"),
                        OutboxStatus.valueOf(resultSet.getString("status")),
                        resultSet.getInt("retry_count"),
                        resultSet.getTimestamp("next_attempt_at").toInstant(),
                        resultSet.getTimestamp("published_at") == null
                                ? null
                                : resultSet.getTimestamp("published_at").toInstant(),
                        resultSet.getString("last_error"),
                        resultSet.getTimestamp("created_at").toInstant()),
                parameters.toArray());
    }
}
