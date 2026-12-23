package com.example.eventsourcedpayment.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists durable initiation idempotency mappings.
 */
@Repository
public class PaymentIdempotencyRepository {

    private final JdbcTemplate jdbcTemplate;

    /**
     * Creates the repository.
     *
     * @param jdbcTemplate JDBC access used for mappings
     */
    public PaymentIdempotencyRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Attempts to claim an idempotency key for a payment.
     *
     * @param idempotencyKey initiation key
     * @param paymentId candidate payment identifier
     * @param createdAt mapping creation time
     * @return {@code true} when this transaction claimed the key
     */
    public boolean claim(String idempotencyKey, UUID paymentId, Instant createdAt) {
        final int inserted = jdbcTemplate.update("""
                INSERT INTO payment_idempotency (idempotency_key, payment_id, created_at)
                VALUES (?, ?, ?)
                ON CONFLICT (idempotency_key) DO NOTHING
                """, idempotencyKey, paymentId, Timestamp.from(createdAt));
        return inserted == 1;
    }

    /**
     * Looks up the payment associated with an idempotency key.
     *
     * @param idempotencyKey initiation key
     * @return mapped payment identifier when present
     */
    public Optional<UUID> findPaymentId(String idempotencyKey) {
        return jdbcTemplate.query("""
                        SELECT payment_id
                        FROM payment_idempotency
                        WHERE idempotency_key = ?
                        """,
                (resultSet, rowNumber) -> UUID.fromString(resultSet.getString("payment_id")),
                idempotencyKey)
                .stream()
                .findFirst();
    }
}
