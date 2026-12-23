package com.payments.cqrs.outbox;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Claims due outbox rows and persists relay delivery state.
 */
@Repository
public class OutboxRelayRepository {

    private static final RowMapper<OutboxEventRow> ROW_MAPPER = (resultSet, rowNumber) -> new OutboxEventRow(
            UUID.fromString(resultSet.getString("id")),
            resultSet.getString("aggregate_type"),
            UUID.fromString(resultSet.getString("aggregate_id")),
            resultSet.getString("event_type"),
            resultSet.getLong("aggregate_version"),
            resultSet.getString("payload"),
            resultSet.getInt("retry_count"),
            resultSet.getTimestamp("created_at").toInstant());

    private final JdbcTemplate jdbcTemplate;

    /**
     * Creates the relay-side outbox repository.
     *
     * @param jdbcTemplate JDBC access for outbox rows
     */
    public OutboxRelayRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Claims due pending rows without blocking competing relay workers.
     *
     * @param now claim time
     * @param limit maximum rows to lock
     * @return locked due rows
     */
    public List<OutboxEventRow> claimDue(Instant now, int limit) {
        return jdbcTemplate.query("""
                        SELECT id, aggregate_type, aggregate_id, event_type,
                               aggregate_version, payload::TEXT, retry_count, created_at
                        FROM write_model.outbox_events
                        WHERE status = 'PENDING'
                          AND next_attempt_at <= ?
                        ORDER BY next_attempt_at, created_at, id
                        FOR UPDATE SKIP LOCKED
                        LIMIT ?
                        """,
                ROW_MAPPER,
                Timestamp.from(now),
                limit);
    }

    /**
     * Marks a successfully projected event as published.
     *
     * @param id outbox identifier
     * @param publishedAt projection completion timestamp
     * @return number of updated rows
     */
    public int markPublished(UUID id, Instant publishedAt) {
        return jdbcTemplate.update("""
                        UPDATE write_model.outbox_events
                        SET status = 'PUBLISHED',
                            published_at = ?
                        WHERE id = ?
                          AND status = 'PENDING'
                        """,
                Timestamp.from(publishedAt),
                id);
    }

    /**
     * Records a failed relay attempt and its next eligible time.
     *
     * @param id outbox identifier
     * @param retryCount incremented attempt count
     * @param status resulting pending or dead-letter status
     * @param nextAttemptAt next eligible retry time
     * @return number of updated rows
     */
    public int markFailed(
            UUID id,
            int retryCount,
            OutboxStatus status,
            Instant nextAttemptAt) {
        return jdbcTemplate.update("""
                        UPDATE write_model.outbox_events
                        SET retry_count = ?,
                            status = ?,
                            next_attempt_at = ?
                        WHERE id = ?
                          AND status = 'PENDING'
                        """,
                retryCount,
                status.name(),
                Timestamp.from(nextAttemptAt),
                id);
    }

    /**
     * Counts rows in a relay status.
     *
     * @param status outbox status
     * @return matching row count
     */
    public long countByStatus(OutboxStatus status) {
        final Long count = jdbcTemplate.queryForObject("""
                        SELECT COUNT(*)
                        FROM write_model.outbox_events
                        WHERE status = ?
                        """,
                Long.class,
                status.name());
        return count == null ? 0 : count;
    }

    /**
     * Returns the age of the oldest pending row.
     *
     * @param now observation time
     * @return age in whole seconds, or zero when no pending rows exist
     */
    public double pendingLagSeconds(Instant now) {
        final Double lag = jdbcTemplate.queryForObject("""
                        SELECT EXTRACT(EPOCH FROM (?::TIMESTAMPTZ - MIN(created_at)))
                        FROM write_model.outbox_events
                        WHERE status = 'PENDING'
                        """,
                Double.class,
                Timestamp.from(now));
        return lag == null ? 0 : Math.max(0, lag);
    }
}
