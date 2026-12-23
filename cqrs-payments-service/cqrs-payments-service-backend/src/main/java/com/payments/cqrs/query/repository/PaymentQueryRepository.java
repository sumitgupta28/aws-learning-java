package com.payments.cqrs.query.repository;

import com.payments.cqrs.query.model.PaymentCursor;
import com.payments.cqrs.query.model.PaymentSummary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Reads projected payment state without accessing command tables.
 */
@Repository
public class PaymentQueryRepository {

    private static final String SELECT_SUMMARY = """
            SELECT payment_id, merchant_id, order_id, amount_cents,
                   captured_cents, refunded_cents, net_settled_cents,
                   currency, status, last_event_type, last_version,
                   created_at, updated_at, projected_at
            FROM read_model.payment_summary_view
            """;

    private static final RowMapper<PaymentSummary> SUMMARY_MAPPER = (resultSet, rowNumber) -> new PaymentSummary(
            UUID.fromString(resultSet.getString("payment_id")),
            resultSet.getString("merchant_id"),
            resultSet.getString("order_id"),
            resultSet.getLong("amount_cents"),
            resultSet.getLong("captured_cents"),
            resultSet.getLong("refunded_cents"),
            resultSet.getLong("net_settled_cents"),
            resultSet.getString("currency"),
            resultSet.getString("status"),
            resultSet.getString("last_event_type"),
            resultSet.getLong("last_version"),
            resultSet.getTimestamp("created_at").toInstant(),
            resultSet.getTimestamp("updated_at").toInstant(),
            resultSet.getTimestamp("projected_at").toInstant());

    private final JdbcTemplate jdbcTemplate;

    /**
     * Creates the query repository.
     *
     * @param jdbcTemplate JDBC access to read-model tables
     */
    public PaymentQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Finds one projected payment.
     *
     * @param paymentId payment identifier
     * @return projected payment when present
     */
    public Optional<PaymentSummary> findById(UUID paymentId) {
        return jdbcTemplate.query(
                        SELECT_SUMMARY + "\nWHERE payment_id = ?",
                        SUMMARY_MAPPER,
                        paymentId)
                .stream()
                .findFirst();
    }

    /**
     * Finds a merchant page in stable keyset order.
     *
     * @param merchantId merchant identifier
     * @param cursor decoded prior position, or {@code null} for the first page
     * @param limitPlusOne requested limit plus one lookahead row
     * @return projected payments
     */
    public List<PaymentSummary> findByMerchant(
            String merchantId,
            PaymentCursor cursor,
            int limitPlusOne) {
        if (cursor == null) {
            return jdbcTemplate.query("""
                            SELECT payment_id, merchant_id, order_id, amount_cents,
                                   captured_cents, refunded_cents, net_settled_cents,
                                   currency, status, last_event_type, last_version,
                                   created_at, updated_at, projected_at
                            FROM read_model.payment_summary_view
                            WHERE merchant_id = ?
                            ORDER BY created_at DESC, payment_id DESC
                            LIMIT ?
                            """,
                    SUMMARY_MAPPER,
                    merchantId,
                    limitPlusOne);
        }
        return jdbcTemplate.query("""
                        SELECT payment_id, merchant_id, order_id, amount_cents,
                               captured_cents, refunded_cents, net_settled_cents,
                               currency, status, last_event_type, last_version,
                               created_at, updated_at, projected_at
                        FROM read_model.payment_summary_view
                        WHERE merchant_id = ?
                          AND (created_at, payment_id) < (?, ?)
                        ORDER BY created_at DESC, payment_id DESC
                        LIMIT ?
                        """,
                SUMMARY_MAPPER,
                merchantId,
                Timestamp.from(cursor.createdAt()),
                cursor.paymentId(),
                limitPlusOne);
    }
}
