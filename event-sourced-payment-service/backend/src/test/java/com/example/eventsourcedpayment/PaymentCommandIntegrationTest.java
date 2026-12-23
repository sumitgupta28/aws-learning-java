package com.example.eventsourcedpayment;

import com.example.eventsourcedpayment.dto.AuthorizePaymentRequest;
import com.example.eventsourcedpayment.dto.InitiatePaymentRequest;
import com.example.eventsourcedpayment.dto.PaymentInitiationResult;
import com.example.eventsourcedpayment.exceptions.IdempotencyConflictException;
import com.example.eventsourcedpayment.exceptions.OptimisticConcurrencyException;
import com.example.eventsourcedpayment.model.PaymentInitiated;
import com.example.eventsourcedpayment.service.PaymentCommandService;
import com.example.eventsourcedpayment.service.PaymentEventPersistenceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/postgres",
        "spring.datasource.username=payments",
        "spring.datasource.password=payments"
})
@AutoConfigureMockMvc
class PaymentCommandIntegrationTest {

    @Autowired
    private PaymentCommandService commandService;

    @Autowired
    private PaymentEventPersistenceService persistenceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void clearPaymentData() {
        jdbcTemplate.execute("""
                TRUNCATE TABLE
                    outbox_events,
                    event_store,
                    payment_idempotency,
                    payment_summary_view,
                    payment_audit_timeline,
                    daily_settlement_ledger,
                    projection_applied_events
                """);
        jdbcTemplate.update("""
                UPDATE projection_checkpoint
                SET last_global_position = 0, updated_at = NOW()
                WHERE projector_name = 'payment-projector'
                """);
    }

    @Test
    void initiationPersistsOneEventAndOutboxRowAndIsIdempotent() {
        final InitiatePaymentRequest request = initiation("idempotency-1", "order-1");

        final PaymentInitiationResult first = commandService.initiate(request);
        final PaymentInitiationResult duplicate = commandService.initiate(request);

        assertThat(first.created()).isTrue();
        assertThat(duplicate.created()).isFalse();
        assertThat(duplicate.payment().paymentId()).isEqualTo(first.payment().paymentId());
        assertThat(count("event_store")).isOne();
        assertThat(count("outbox_events")).isOne();
        assertThat(count("payment_idempotency")).isOne();
    }

    @Test
    void idempotencyKeyCannotBeReusedForDifferentPayload() {
        commandService.initiate(initiation("idempotency-2", "order-2"));

        assertThatThrownBy(() -> commandService.initiate(
                initiation("idempotency-2", "different-order")))
                .isInstanceOf(IdempotencyConflictException.class);
        assertThat(count("event_store")).isOne();
    }

    @Test
    void eventAndOutboxAreRolledBackTogether() {
        final PaymentInitiated event = new PaymentInitiated(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "order-atomic",
                new BigDecimal("10.00"),
                "USD",
                "idempotency-atomic",
                Instant.parse("2026-01-10T10:00:00Z"));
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
                        ) VALUES (?, ?, ?, 'PaymentInitiated', '{}'::JSONB, 'PENDING', 0, NOW(), NOW())
                        """,
                UUID.randomUUID(),
                event.eventId(),
                event.paymentId());

        assertThatThrownBy(() -> persistenceService.append(event, 1))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);

        assertThat(count("event_store")).isZero();
        assertThat(count("outbox_events")).isOne();
    }

    @Test
    void staleAggregateVersionDoesNotAppendEventOrOutbox() {
        final PaymentInitiationResult result = commandService.initiate(
                initiation("idempotency-stale", "order-stale"));
        final UUID paymentId = result.payment().paymentId();
        final AuthorizePaymentRequest first = authorization(1);

        commandService.authorize(paymentId, first);

        assertThatThrownBy(() -> commandService.authorize(paymentId, first))
                .isInstanceOf(OptimisticConcurrencyException.class);
        assertThat(count("event_store")).isEqualTo(2);
        assertThat(count("outbox_events")).isEqualTo(2);
    }

    @Test
    void staleCommandMapsToHttpConflict() throws Exception {
        final String initiationPayload = objectMapper.writeValueAsString(
                initiation("idempotency-http", "order-http"));
        final String response = mockMvc.perform(post("/api/payments")
                        .contentType(APPLICATION_JSON)
                        .content(initiationPayload))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        final UUID paymentId = UUID.fromString(
                objectMapper.readTree(response).get("paymentId").asText());
        final String authorizationPayload = objectMapper.writeValueAsString(authorization(1));

        mockMvc.perform(post("/api/payments/{paymentId}/authorize", paymentId)
                        .contentType(APPLICATION_JSON)
                        .content(authorizationPayload))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/payments/{paymentId}/authorize", paymentId)
                        .contentType(APPLICATION_JSON)
                        .content(authorizationPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPTIMISTIC_CONCURRENCY"));
    }

    private long count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    private static InitiatePaymentRequest initiation(String idempotencyKey, String orderId) {
        return new InitiatePaymentRequest(
                orderId,
                new BigDecimal("100.00"),
                "USD",
                idempotencyKey);
    }

    private static AuthorizePaymentRequest authorization(long expectedVersion) {
        return new AuthorizePaymentRequest(
                expectedVersion,
                "auth-1",
                new BigDecimal("100.00"),
                Instant.now().plusSeconds(3600),
                "USD",
                false,
                null,
                null);
    }
}
