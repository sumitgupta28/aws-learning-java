package com.example.eventsourcedpayment.repository;

import com.example.eventsourcedpayment.model.PaymentAuthorizationFailed;
import com.example.eventsourcedpayment.model.PaymentAuthorized;
import com.example.eventsourcedpayment.model.PaymentCancelled;
import com.example.eventsourcedpayment.model.PaymentCaptured;
import com.example.eventsourcedpayment.model.PaymentEvent;
import com.example.eventsourcedpayment.model.PaymentInitiated;
import com.example.eventsourcedpayment.model.PaymentRefunded;
import com.example.eventsourcedpayment.model.PaymentStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Maintains and queries the payment CQRS read models.
 */
@Repository
public class PaymentProjectionRepository {

    private final JdbcTemplate jdbcTemplate;

    /**
     * Creates the projection repository.
     *
     * @param jdbcTemplate JDBC access for projection tables
     */
    public PaymentProjectionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Marks an event as applied for the current projection generation.
     *
     * @param storedEvent event envelope
     * @return {@code true} when this transaction owns application of the event
     */
    public boolean claimEvent(StoredPaymentEvent storedEvent) {
        return jdbcTemplate.update("""
                        INSERT INTO projection_applied_events (event_id, global_position)
                        VALUES (?, ?)
                        ON CONFLICT (event_id) DO NOTHING
                        """,
                storedEvent.event().eventId(),
                storedEvent.globalPosition()) == 1;
    }

    /**
     * Applies one event to all payment read models.
     *
     * @param storedEvent event and ordering data
     */
    public void apply(StoredPaymentEvent storedEvent) {
        final PaymentEvent event = storedEvent.event();
        switch (event) {
            case PaymentInitiated initiated -> applyInitiated(storedEvent, initiated);
            case PaymentAuthorized authorized -> applyAuthorized(storedEvent, authorized);
            case PaymentAuthorizationFailed failed -> applyFailed(storedEvent, failed);
            case PaymentCaptured captured -> applyCaptured(storedEvent, captured);
            case PaymentRefunded refunded -> applyRefunded(storedEvent, refunded);
            case PaymentCancelled cancelled -> applyCancelled(storedEvent, cancelled);
        }
        appendTimeline(storedEvent);
    }

    /**
     * Clears read models and event-application deduplication for rebuild.
     */
    public void clearForRebuild() {
        jdbcTemplate.execute("""
                TRUNCATE TABLE
                    payment_summary_view,
                    payment_audit_timeline,
                    daily_settlement_ledger,
                    projection_applied_events
                """);
    }

    /**
     * Lists projected payments.
     *
     * @return payment summaries ordered by update time
     */
    public List<PaymentSummaryRow> findAll() {
        return jdbcTemplate.query("""
                        SELECT payment_id, order_id, status, currency,
                               authorized_amount, captured_amount, refunded_amount,
                               current_version, updated_at
                        FROM payment_summary_view
                        ORDER BY updated_at DESC, payment_id
                        """,
                this::mapSummary);
    }

    /**
     * Finds a projected payment summary.
     *
     * @param paymentId payment identifier
     * @return summary when present
     */
    public Optional<PaymentSummaryRow> findByPaymentId(UUID paymentId) {
        return jdbcTemplate.query("""
                        SELECT payment_id, order_id, status, currency,
                               authorized_amount, captured_amount, refunded_amount,
                               current_version, updated_at
                        FROM payment_summary_view
                        WHERE payment_id = ?
                        """,
                this::mapSummary,
                paymentId)
                .stream()
                .findFirst();
    }

    /**
     * Lists the projected timeline for one payment.
     *
     * @param paymentId payment identifier
     * @return ordered timeline
     */
    public List<PaymentTimelineRow> findTimeline(UUID paymentId) {
        return jdbcTemplate.query("""
                        SELECT event_id, payment_id, sequence_no, event_type,
                               summary, actor_or_ref, occurred_at
                        FROM payment_audit_timeline
                        WHERE payment_id = ?
                        ORDER BY sequence_no
                        """,
                (resultSet, rowNumber) -> new PaymentTimelineRow(
                        UUID.fromString(resultSet.getString("event_id")),
                        UUID.fromString(resultSet.getString("payment_id")),
                        resultSet.getLong("sequence_no"),
                        resultSet.getString("event_type"),
                        resultSet.getString("summary"),
                        resultSet.getString("actor_or_ref"),
                        resultSet.getTimestamp("occurred_at").toInstant()),
                paymentId);
    }

    /**
     * Lists daily settlement ledger rows.
     *
     * @return ledger ordered newest first
     */
    public List<DailyLedgerRow> findLedger() {
        return jdbcTemplate.query("""
                        SELECT settlement_date, currency, gross_captured,
                               total_refunded, net_settled
                        FROM daily_settlement_ledger
                        ORDER BY settlement_date DESC, currency
                        """,
                (resultSet, rowNumber) -> new DailyLedgerRow(
                        resultSet.getDate("settlement_date").toLocalDate(),
                        resultSet.getString("currency"),
                        resultSet.getBigDecimal("gross_captured"),
                        resultSet.getBigDecimal("total_refunded"),
                        resultSet.getBigDecimal("net_settled")));
    }

    private void applyInitiated(StoredPaymentEvent stored, PaymentInitiated event) {
        jdbcTemplate.update("""
                        INSERT INTO payment_summary_view (
                            payment_id, order_id, status, currency,
                            authorized_amount, captured_amount, refunded_amount,
                            current_version, updated_at
                        )
                        VALUES (?, ?, 'INITIATED', ?, 0, 0, 0, ?, ?)
                        ON CONFLICT (payment_id) DO UPDATE
                        SET current_version = EXCLUDED.current_version,
                            updated_at = EXCLUDED.updated_at
                        """,
                event.paymentId(),
                event.orderId(),
                event.currency(),
                stored.aggregateVersion(),
                Timestamp.from(event.occurredAt()));
    }

    private void applyAuthorized(StoredPaymentEvent stored, PaymentAuthorized event) {
        jdbcTemplate.update("""
                        UPDATE payment_summary_view
                        SET authorized_amount = ?,
                            status = ?,
                            current_version = ?,
                            updated_at = ?
                        WHERE payment_id = ?
                        """,
                event.authorizedAmount(),
                PaymentStatus.AUTHORIZED.name(),
                stored.aggregateVersion(),
                Timestamp.from(event.occurredAt()),
                event.paymentId());
    }

    private void applyFailed(StoredPaymentEvent stored, PaymentAuthorizationFailed event) {
        updateSummary(event.paymentId(), PaymentStatus.AUTHORIZATION_FAILED,
                stored.aggregateVersion(), event.occurredAt());
    }

    private void applyCaptured(StoredPaymentEvent stored, PaymentCaptured event) {
        jdbcTemplate.update("""
                        UPDATE payment_summary_view
                        SET captured_amount = captured_amount + ?,
                            status = CASE
                                WHEN captured_amount + ? = authorized_amount THEN 'CAPTURED'
                                ELSE 'AUTHORIZED'
                            END,
                            current_version = ?,
                            updated_at = ?
                        WHERE payment_id = ?
                        """,
                event.capturedAmount(),
                event.capturedAmount(),
                stored.aggregateVersion(),
                Timestamp.from(event.occurredAt()),
                event.paymentId());
        updateLedger(
                event.occurredAt(),
                currency(event.paymentId()),
                event.capturedAmount(),
                BigDecimal.ZERO);
    }

    private void applyRefunded(StoredPaymentEvent stored, PaymentRefunded event) {
        jdbcTemplate.update("""
                        UPDATE payment_summary_view
                        SET refunded_amount = refunded_amount + ?,
                            status = CASE
                                WHEN refunded_amount + ? = captured_amount THEN 'REFUNDED'
                                ELSE 'PARTIALLY_REFUNDED'
                            END,
                            current_version = ?,
                            updated_at = ?
                        WHERE payment_id = ?
                        """,
                event.refundedAmount(),
                event.refundedAmount(),
                stored.aggregateVersion(),
                Timestamp.from(event.occurredAt()),
                event.paymentId());
        updateLedger(
                event.occurredAt(),
                currency(event.paymentId()),
                BigDecimal.ZERO,
                event.refundedAmount());
    }

    private void applyCancelled(StoredPaymentEvent stored, PaymentCancelled event) {
        updateSummary(event.paymentId(), PaymentStatus.CANCELLED,
                stored.aggregateVersion(), event.occurredAt());
    }

    private void updateSummary(
            UUID paymentId,
            PaymentStatus status,
            long aggregateVersion,
            java.time.Instant occurredAt) {
        jdbcTemplate.update("""
                        UPDATE payment_summary_view
                        SET status = ?,
                            current_version = ?,
                            updated_at = ?
                        WHERE payment_id = ?
                        """,
                status.name(),
                aggregateVersion,
                Timestamp.from(occurredAt),
                paymentId);
    }

    private void appendTimeline(StoredPaymentEvent storedEvent) {
        final PaymentEvent event = storedEvent.event();
        final String summary;
        final String reference;
        switch (event) {
            case PaymentInitiated initiated -> {
                summary = "Payment initiated for order " + initiated.orderId()
                        + " with " + initiated.amount() + " " + initiated.currency();
                reference = initiated.orderId();
            }
            case PaymentAuthorized authorized -> {
                summary = "Authorized " + authorized.authorizedAmount();
                reference = authorized.authorizationRef();
            }
            case PaymentAuthorizationFailed failed -> {
                summary = "Authorization declined: " + failed.declineCode() + " - " + failed.reason();
                reference = failed.declineCode();
            }
            case PaymentCaptured captured -> {
                summary = "Captured " + captured.capturedAmount();
                reference = captured.captureRef();
            }
            case PaymentRefunded refunded -> {
                summary = "Refunded " + refunded.refundedAmount() + " - " + refunded.reason();
                reference = refunded.refundRef();
            }
            case PaymentCancelled cancelled -> {
                summary = "Cancelled - " + cancelled.reason();
                reference = null;
            }
        }
        jdbcTemplate.update("""
                        INSERT INTO payment_audit_timeline (
                            event_id, payment_id, sequence_no, event_type,
                            summary, actor_or_ref, occurred_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (event_id) DO NOTHING
                        """,
                event.eventId(),
                event.paymentId(),
                storedEvent.aggregateVersion(),
                event.getClass().getSimpleName(),
                summary,
                reference,
                Timestamp.from(event.occurredAt()));
    }

    private void updateLedger(
            java.time.Instant occurredAt,
            String currency,
            BigDecimal captured,
            BigDecimal refunded) {
        final Date settlementDate = Date.valueOf(occurredAt.atZone(ZoneOffset.UTC).toLocalDate());
        jdbcTemplate.update("""
                        INSERT INTO daily_settlement_ledger (
                            settlement_date, currency, gross_captured,
                            total_refunded, net_settled
                        )
                        VALUES (?, ?, ?, ?, ?)
                        ON CONFLICT (settlement_date, currency) DO UPDATE
                        SET gross_captured = daily_settlement_ledger.gross_captured + EXCLUDED.gross_captured,
                            total_refunded = daily_settlement_ledger.total_refunded + EXCLUDED.total_refunded,
                            net_settled = daily_settlement_ledger.net_settled
                                + EXCLUDED.gross_captured
                                - EXCLUDED.total_refunded
                        """,
                settlementDate,
                currency,
                captured,
                refunded,
                captured.subtract(refunded));
    }

    private String currency(UUID paymentId) {
        return jdbcTemplate.queryForObject(
                "SELECT currency FROM payment_summary_view WHERE payment_id = ?",
                String.class,
                paymentId);
    }

    private PaymentSummaryRow mapSummary(java.sql.ResultSet resultSet, int rowNumber) throws java.sql.SQLException {
        return new PaymentSummaryRow(
                UUID.fromString(resultSet.getString("payment_id")),
                resultSet.getString("order_id"),
                PaymentStatus.valueOf(resultSet.getString("status")),
                resultSet.getString("currency"),
                resultSet.getBigDecimal("authorized_amount"),
                resultSet.getBigDecimal("captured_amount"),
                resultSet.getBigDecimal("refunded_amount"),
                resultSet.getLong("current_version"),
                resultSet.getTimestamp("updated_at").toInstant());
    }
}
