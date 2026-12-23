package com.example.eventsourcedpayment.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * Reads and advances projection checkpoint state.
 */
@Repository
public class ProjectionCheckpointRepository {

    /**
     * Checkpoint name for the payment read models.
     */
    public static final String PAYMENT_PROJECTOR = "payment-projector";

    private final JdbcTemplate jdbcTemplate;

    /**
     * Creates the checkpoint repository.
     *
     * @param jdbcTemplate JDBC access for checkpoints
     */
    public ProjectionCheckpointRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Locks and reads the payment projector checkpoint.
     *
     * @return locked checkpoint state
     */
    public ProjectionCheckpoint lock() {
        return jdbcTemplate.queryForObject("""
                        SELECT projector_name, last_global_position, updated_at
                        FROM projection_checkpoint
                        WHERE projector_name = ?
                        FOR UPDATE
                        """,
                (resultSet, rowNumber) -> new ProjectionCheckpoint(
                        resultSet.getString("projector_name"),
                        resultSet.getLong("last_global_position"),
                        resultSet.getTimestamp("updated_at").toInstant()),
                PAYMENT_PROJECTOR);
    }

    /**
     * Advances the projector checkpoint.
     *
     * @param globalPosition committed event position
     * @param updatedAt checkpoint timestamp
     */
    public void update(long globalPosition, Instant updatedAt) {
        jdbcTemplate.update("""
                        UPDATE projection_checkpoint
                        SET last_global_position = ?,
                            updated_at = ?
                        WHERE projector_name = ?
                        """,
                globalPosition,
                Timestamp.from(updatedAt),
                PAYMENT_PROJECTOR);
    }

    /**
     * Reads the current checkpoint without locking.
     *
     * @return checkpoint state
     */
    public ProjectionCheckpoint find() {
        return jdbcTemplate.queryForObject("""
                        SELECT projector_name, last_global_position, updated_at
                        FROM projection_checkpoint
                        WHERE projector_name = ?
                        """,
                (resultSet, rowNumber) -> new ProjectionCheckpoint(
                        resultSet.getString("projector_name"),
                        resultSet.getLong("last_global_position"),
                        resultSet.getTimestamp("updated_at").toInstant()),
                PAYMENT_PROJECTOR);
    }
}
