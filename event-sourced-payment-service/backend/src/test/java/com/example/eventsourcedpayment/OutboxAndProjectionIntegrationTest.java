package com.example.eventsourcedpayment;

import com.example.eventsourcedpayment.dto.AuthorizePaymentRequest;
import com.example.eventsourcedpayment.dto.CapturePaymentRequest;
import com.example.eventsourcedpayment.dto.InitiatePaymentRequest;
import com.example.eventsourcedpayment.dto.PaymentInitiationResult;
import com.example.eventsourcedpayment.dto.PaymentSummaryResponse;
import com.example.eventsourcedpayment.dto.RefundPaymentRequest;
import com.example.eventsourcedpayment.model.OutboxStatus;
import com.example.eventsourcedpayment.model.PaymentStatus;
import com.example.eventsourcedpayment.repository.OutboxRepository;
import com.example.eventsourcedpayment.repository.PaymentProjectionRepository;
import com.example.eventsourcedpayment.service.OutboxRelayService;
import com.example.eventsourcedpayment.service.PaymentCommandService;
import com.example.eventsourcedpayment.service.PaymentProjectionService;
import com.example.eventsourcedpayment.service.PaymentQueryService;
import com.example.eventsourcedpayment.service.SampleDataService;
import com.example.eventsourcedpayment.service.SimulatedEventDispatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/postgres",
        "spring.datasource.username=payments",
        "spring.datasource.password=payments",
        "app.outbox.enabled=false",
        "app.projection.enabled=false"
})
class OutboxAndProjectionIntegrationTest {

    @Autowired
    private PaymentCommandService commandService;

    @Autowired
    private OutboxRelayService relayService;

    @Autowired
    private SimulatedEventDispatcher dispatcher;

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private PaymentProjectionService projectionService;

    @Autowired
    private PaymentProjectionRepository projectionRepository;

    @Autowired
    private PaymentQueryService queryService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SampleDataService sampleDataService;

    @BeforeEach
    void resetData() {
        dispatcher.configureFailures(false, 0);
        jdbcTemplate.execute("""
                TRUNCATE TABLE
                    outbox_events,
                    event_store,
                    payment_idempotency,
                    payment_summary_view,
                    payment_audit_timeline,
                    daily_settlement_ledger,
                    projection_applied_events
                RESTART IDENTITY
                """);
        jdbcTemplate.update("""
                UPDATE projection_checkpoint
                SET last_global_position = 0, updated_at = NOW()
                WHERE projector_name = 'payment-projector'
                """);
    }

    @Test
    void relayRetriesFailureAndThenPublishes() {
        commandService.initiate(initiation("relay-key", "relay-order"));
        dispatcher.configureFailures(true, 1);

        assertThat(relayService.relayNow()).isOne();
        assertThat(outboxRepository.findAll(OutboxStatus.PENDING)).singleElement()
                .satisfies(row -> {
                    assertThat(row.retryCount()).isOne();
                    assertThat(row.lastError()).contains("Simulated downstream failure");
                });

        jdbcTemplate.update("""
                UPDATE outbox_events
                SET next_attempt_at = NOW() - INTERVAL '1 second'
                WHERE status = 'PENDING'
                """);
        dispatcher.configureFailures(false, 0);
        assertThat(relayService.relayNow()).isOne();
        assertThat(outboxRepository.findAll(OutboxStatus.PUBLISHED)).singleElement()
                .satisfies(row -> {
                    assertThat(row.retryCount()).isOne();
                    assertThat(row.publishedAt()).isNotNull();
                    assertThat(row.lastError()).isNull();
                });
    }

    @Test
    void projectionsAreIdempotentAndCanBeRebuiltFromEventLog() {
        final UUID paymentId = createCapturedAndPartiallyRefundedPayment();

        assertThat(projectionService.projectNextBatch()).isEqualTo(5);
        assertThat(projectionService.projectNextBatch()).isZero();

        final PaymentSummaryResponse beforeRebuild = queryService.findById(paymentId);
        assertThat(beforeRebuild.status()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(beforeRebuild.authorizedAmount()).isEqualByComparingTo("100.00");
        assertThat(beforeRebuild.capturedAmount()).isEqualByComparingTo("100.00");
        assertThat(beforeRebuild.refundedAmount()).isEqualByComparingTo("20.00");
        assertThat(queryService.findTimeline(paymentId)).hasSize(5);
        assertThat(queryService.findLedger()).singleElement()
                .satisfies(row -> {
                    assertThat(row.grossCaptured()).isEqualByComparingTo("100.00");
                    assertThat(row.totalRefunded()).isEqualByComparingTo("20.00");
                    assertThat(row.netSettled()).isEqualByComparingTo("80.00");
                });

        assertThat(projectionService.rebuild()).isEqualTo(5);
        assertThat(queryService.findById(paymentId)).usingRecursiveComparison()
                .ignoringFields("updatedAt")
                .isEqualTo(beforeRebuild);
        assertThat(queryService.findTimeline(paymentId)).hasSize(5);
        assertThat(projectionRepository.findLedger()).singleElement()
                .satisfies(row -> {
                    assertThat(row.grossCaptured()).isEqualByComparingTo("100.00");
                    assertThat(row.totalRefunded()).isEqualByComparingTo("20.00");
                    assertThat(row.netSettled()).isEqualByComparingTo("80.00");
                });
    }

    @Test
    void rehydratesHistoricalPaymentVersions() {
        final UUID paymentId = createCapturedAndPartiallyRefundedPayment();

        assertThat(queryService.rehydrate(paymentId, 1L).payment().status())
                .isEqualTo(PaymentStatus.INITIATED);
        assertThat(queryService.rehydrate(paymentId, 3L).payment().status())
                .isEqualTo(PaymentStatus.AUTHORIZED);
        assertThat(queryService.rehydrate(paymentId, 3L).payment().capturedAmount())
                .isEqualByComparingTo("60.00");
        assertThat(queryService.rehydrate(paymentId, null).payment().status())
                .isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
    }

    @Test
    void seedDataIsIdempotentAndCoversRepresentativeStates() {
        assertThat(sampleDataService.seed()).isEqualTo(6);
        assertThat(sampleDataService.seed()).isZero();

        projectionService.rebuild();
        assertThat(queryService.findAll())
                .extracting(PaymentSummaryResponse::status)
                .containsExactlyInAnyOrder(
                        PaymentStatus.INITIATED,
                        PaymentStatus.AUTHORIZED,
                        PaymentStatus.CAPTURED,
                        PaymentStatus.PARTIALLY_REFUNDED,
                        PaymentStatus.CANCELLED,
                        PaymentStatus.AUTHORIZATION_FAILED);
    }

    private UUID createCapturedAndPartiallyRefundedPayment() {
        final PaymentInitiationResult initiated = commandService.initiate(
                initiation("projection-key", "projection-order"));
        final UUID paymentId = initiated.payment().paymentId();
        commandService.authorize(paymentId, new AuthorizePaymentRequest(
                1,
                "auth-1",
                new BigDecimal("100.00"),
                Instant.now().plusSeconds(3600),
                "USD",
                false,
                null,
                null));
        commandService.capture(paymentId, new CapturePaymentRequest(
                2,
                "capture-1",
                new BigDecimal("60.00"),
                "USD"));
        commandService.capture(paymentId, new CapturePaymentRequest(
                3,
                "capture-2",
                new BigDecimal("40.00"),
                "USD"));
        commandService.refund(paymentId, new RefundPaymentRequest(
                4,
                "refund-1",
                new BigDecimal("20.00"),
                "USD",
                "customer request"));
        return paymentId;
    }

    private static InitiatePaymentRequest initiation(String key, String orderId) {
        return new InitiatePaymentRequest(
                orderId,
                new BigDecimal("100.00"),
                "USD",
                key);
    }
}
