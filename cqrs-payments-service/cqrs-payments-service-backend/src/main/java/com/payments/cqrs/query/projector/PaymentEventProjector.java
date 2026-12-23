package com.payments.cqrs.query.projector;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/**
 * Projects outbox payload snapshots into the CQRS read model.
 */
@Service
public class PaymentEventProjector {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Creates the payment event projector.
     *
     * @param jdbcTemplate JDBC access to read-model tables
     * @param objectMapper outbox JSON parser
     */
    public PaymentEventProjector(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Applies an event using a version-guarded atomic upsert.
     *
     * @param eventType stable event type
     * @param aggregateVersion expected snapshot version
     * @param payload serialized full event envelope
     * @param projectedAt projection timestamp
     * @return {@code true} if the snapshot advanced the projection
     */
    public boolean project(
            String eventType,
            long aggregateVersion,
            String payload,
            Instant projectedAt) {
        final JsonNode payment = readPayment(payload, aggregateVersion);
        final UUID paymentId = UUID.fromString(payment.required("id").asText());
        final String merchantId = payment.required("merchantId").asText();
        final String orderId = payment.required("orderId").asText();
        final long amountCents = payment.required("amountCents").asLong();
        final long capturedCents = payment.required("capturedCents").asLong();
        final long refundedCents = payment.required("refundedCents").asLong();
        final long netSettledCents = Math.subtractExact(capturedCents, refundedCents);
        final String currency = payment.required("currency").asText();
        final String status = payment.required("status").asText();
        final Instant createdAt = Instant.parse(payment.required("createdAt").asText());
        final Instant updatedAt = Instant.parse(payment.required("updatedAt").asText());

        final int rows = jdbcTemplate.update("""
                        INSERT INTO read_model.payment_summary_view (
                            payment_id, merchant_id, order_id, amount_cents,
                            captured_cents, refunded_cents, net_settled_cents,
                            currency, status, last_event_type, last_version,
                            created_at, updated_at, projected_at
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (payment_id) DO UPDATE
                        SET merchant_id = EXCLUDED.merchant_id,
                            order_id = EXCLUDED.order_id,
                            amount_cents = EXCLUDED.amount_cents,
                            captured_cents = EXCLUDED.captured_cents,
                            refunded_cents = EXCLUDED.refunded_cents,
                            net_settled_cents = EXCLUDED.net_settled_cents,
                            currency = EXCLUDED.currency,
                            status = EXCLUDED.status,
                            last_event_type = EXCLUDED.last_event_type,
                            last_version = EXCLUDED.last_version,
                            created_at = EXCLUDED.created_at,
                            updated_at = EXCLUDED.updated_at,
                            projected_at = EXCLUDED.projected_at
                        WHERE read_model.payment_summary_view.last_version < EXCLUDED.last_version
                        """,
                paymentId,
                merchantId,
                orderId,
                amountCents,
                capturedCents,
                refundedCents,
                netSettledCents,
                currency,
                status,
                eventType,
                aggregateVersion,
                Timestamp.from(createdAt),
                Timestamp.from(updatedAt),
                Timestamp.from(projectedAt));
        return rows == 1;
    }

    private JsonNode readPayment(String payload, long aggregateVersion) {
        try {
            final JsonNode root = objectMapper.readTree(payload);
            final JsonNode payment = root.required("payment");
            if (payment.required("version").asLong() != aggregateVersion) {
                throw new IllegalArgumentException(
                        "Outbox aggregate version does not match payload version");
            }
            return payment;
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Outbox payload is not valid JSON", exception);
        }
    }
}
