package com.payments.cqrs.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.cqrs.IntegrationTestBase;
import com.payments.cqrs.command.dto.AuthorizePaymentRequest;
import com.payments.cqrs.command.dto.PaymentCommandResponse;
import com.payments.cqrs.command.model.Payment;
import com.payments.cqrs.command.model.PaymentEvent;
import com.payments.cqrs.command.service.PaymentCommandService;
import com.payments.cqrs.query.model.PaymentSummary;
import com.payments.cqrs.query.projector.PaymentEventProjector;
import com.payments.cqrs.query.repository.PaymentQueryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxAndProjectionIntegrationTest extends IntegrationTestBase {

    @Autowired
    private PaymentCommandService commandService;

    @Autowired
    private OutboxRelayScheduler relayScheduler;

    @Autowired
    private PaymentEventProjector projector;

    @Autowired
    private PaymentQueryRepository queryRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void relayProjectsAndPublishesCommandOutboxRows() {
        final PaymentCommandResponse command = commandService.authorize(new AuthorizePaymentRequest(
                "merchant-relay",
                "order-relay",
                12_500,
                "USD",
                "relay:order-relay"));

        assertThat(relayScheduler.relayBatch()).isOne();

        assertThat(outboxStatus())
                .contains("PUBLISHED")
                .doesNotContain("PENDING");
        final PaymentSummary projected = queryRepository.findById(command.paymentId()).orElseThrow();
        assertThat(projected.lastVersion()).isEqualTo(1);
        assertThat(projected.lastEventType()).isEqualTo("PaymentAuthorized");
        assertThat(projected.status()).isEqualTo("AUTHORIZED");
    }

    @Test
    void duplicateAndOlderEventsCannotOverwriteNewerProjection() throws Exception {
        final Instant now = Instant.parse("2026-12-23T16:00:00Z");
        final Payment authorized = Payment.authorize(
                "merchant-guard",
                "order-guard",
                "guard:order-guard",
                12_500,
                "USD",
                now);
        final Payment captured = authorized.capture(now.plusSeconds(1));
        final String authorizedPayload = objectMapper.writeValueAsString(
                PaymentEvent.authorized(authorized, now));
        final String capturedPayload = objectMapper.writeValueAsString(
                PaymentEvent.captured(captured, now.plusSeconds(1)));

        assertThat(projector.project(
                "PaymentCaptured",
                captured.version(),
                capturedPayload,
                now.plusSeconds(2))).isTrue();
        assertThat(projector.project(
                "PaymentAuthorized",
                authorized.version(),
                authorizedPayload,
                now.plusSeconds(3))).isFalse();
        assertThat(projector.project(
                "PaymentCaptured",
                captured.version(),
                capturedPayload,
                now.plusSeconds(4))).isFalse();

        final PaymentSummary projected = queryRepository.findById(authorized.id()).orElseThrow();
        assertThat(projected.lastVersion()).isEqualTo(2);
        assertThat(projected.status()).isEqualTo("CAPTURED");
        assertThat(projected.lastEventType()).isEqualTo("PaymentCaptured");
    }

    @Test
    void malformedProjectionPayloadRetriesThenMovesToDeadLetter() {
        final UUID outboxId = UUID.randomUUID();
        final UUID aggregateId = UUID.randomUUID();
        jdbcTemplate.update("""
                        INSERT INTO write_model.outbox_events (
                            id, aggregate_type, aggregate_id, event_type,
                            aggregate_version, payload, status, retry_count,
                            next_attempt_at, created_at
                        )
                        VALUES (?, 'Payment', ?, 'PaymentCaptured', 1,
                                '{"payment":{}}'::JSONB, 'PENDING', 0, NOW(), NOW())
                        """,
                outboxId,
                aggregateId);

        assertThat(relayScheduler.relayBatch()).isOne();
        assertThat(retryState(outboxId)).isEqualTo("PENDING:1");

        jdbcTemplate.update("""
                        UPDATE write_model.outbox_events
                        SET next_attempt_at = NOW()
                        WHERE id = ?
                        """,
                outboxId);
        assertThat(relayScheduler.relayBatch()).isOne();

        assertThat(retryState(outboxId)).isEqualTo("DEAD_LETTER:2");
    }

    private String retryState(UUID outboxId) {
        return jdbcTemplate.queryForObject("""
                        SELECT status || ':' || retry_count
                        FROM write_model.outbox_events
                        WHERE id = ?
                        """,
                String.class,
                outboxId);
    }

    private String outboxStatus() {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM write_model.outbox_events",
                String.class);
    }
}
