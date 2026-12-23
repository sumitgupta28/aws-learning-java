package com.payments.cqrs.command.repository;

import com.payments.cqrs.command.model.Payment;
import com.payments.cqrs.command.model.PaymentStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists and loads the command-side current payment state.
 */
@Repository
public class PaymentRepository {

    private static final String SELECT_PAYMENT = """
            SELECT id, merchant_id, order_id, idempotency_key,
                   amount_cents, captured_cents, refunded_cents,
                   currency, status, version, created_at, updated_at
            FROM write_model.payments
            """;

    private static final RowMapper<Payment> PAYMENT_MAPPER = (resultSet, rowNumber) -> new Payment(
            UUID.fromString(resultSet.getString("id")),
            resultSet.getString("merchant_id"),
            resultSet.getString("order_id"),
            resultSet.getString("idempotency_key"),
            resultSet.getLong("amount_cents"),
            resultSet.getLong("captured_cents"),
            resultSet.getLong("refunded_cents"),
            resultSet.getString("currency"),
            PaymentStatus.valueOf(resultSet.getString("status")),
            resultSet.getLong("version"),
            resultSet.getTimestamp("created_at").toInstant(),
            resultSet.getTimestamp("updated_at").toInstant());

    private final JdbcTemplate jdbcTemplate;

    /**
     * Creates the payment repository.
     *
     * @param jdbcTemplate JDBC access to the write model
     */
    public PaymentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Finds a payment by its identifier.
     *
     * @param paymentId payment identifier
     * @return matching payment when present
     */
    public Optional<Payment> findById(UUID paymentId) {
        return jdbcTemplate.query(
                        SELECT_PAYMENT + "\nWHERE id = ?",
                        PAYMENT_MAPPER,
                        paymentId)
                .stream()
                .findFirst();
    }

    /**
     * Finds a payment by its creation idempotency key.
     *
     * @param idempotencyKey idempotency key
     * @return matching payment when present
     */
    public Optional<Payment> findByIdempotencyKey(String idempotencyKey) {
        return jdbcTemplate.query(
                        SELECT_PAYMENT + "\nWHERE idempotency_key = ?",
                        PAYMENT_MAPPER,
                        idempotencyKey)
                .stream()
                .findFirst();
    }

    /**
     * Inserts a new payment without overwriting a concurrent idempotency winner.
     *
     * @param payment new authorized payment
     * @return {@code true} when the row was inserted
     */
    public boolean insertIfAbsent(Payment payment) {
        return jdbcTemplate.update("""
                        INSERT INTO write_model.payments (
                            id, merchant_id, order_id, idempotency_key,
                            amount_cents, captured_cents, refunded_cents,
                            currency, status, version, created_at, updated_at
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (idempotency_key) DO NOTHING
                        """,
                payment.id(),
                payment.merchantId(),
                payment.orderId(),
                payment.idempotencyKey(),
                payment.amountCents(),
                payment.capturedCents(),
                payment.refundedCents(),
                payment.currency(),
                payment.status().name(),
                payment.version(),
                Timestamp.from(payment.createdAt()),
                Timestamp.from(payment.updatedAt())) == 1;
    }

    /**
     * Applies a payment transition at an expected optimistic version.
     *
     * @param payment updated payment snapshot
     * @param expectedVersion version read before the command
     * @return number of updated rows
     */
    public int updateAtVersion(Payment payment, long expectedVersion) {
        return jdbcTemplate.update("""
                        UPDATE write_model.payments
                        SET captured_cents = ?,
                            refunded_cents = ?,
                            status = ?,
                            version = ?,
                            updated_at = ?
                        WHERE id = ?
                          AND version = ?
                        """,
                payment.capturedCents(),
                payment.refundedCents(),
                payment.status().name(),
                payment.version(),
                Timestamp.from(payment.updatedAt()),
                payment.id(),
                expectedVersion);
    }
}
