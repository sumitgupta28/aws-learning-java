package com.example.payment.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.grpc.payment.v1.PaymentRequest;
import com.example.grpc.payment.v1.PaymentResponse;
import com.example.grpc.payment.v1.PaymentServiceGrpc;
import com.example.grpc.payment.v1.PaymentStatusRequest;
import com.example.grpc.payment.v1.SimulationMode;
import com.example.payment.config.AppProperties;
import com.example.payment.model.Payment;
import com.example.payment.model.PaymentStatus;
import com.example.payment.service.PaymentProcessor;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Exercises the real gRPC adapter over an in-process transport, with the persistence layer mocked. */
class PaymentGrpcServiceTest {

    private final PaymentProcessor processor = mock(PaymentProcessor.class);
    private Server server;
    private ManagedChannel channel;
    private PaymentServiceGrpc.PaymentServiceBlockingStub stub;

    @BeforeEach
    void setUp() throws Exception {
        String name = InProcessServerBuilder.generateName();
        AppProperties properties = new AppProperties(new AppProperties.Simulation(Duration.ofMillis(1500)));
        server = InProcessServerBuilder.forName(name).directExecutor()
                .addService(new PaymentGrpcService(processor, properties))
                .intercept(new RetryAttemptLoggingInterceptor())
                .build().start();
        channel = InProcessChannelBuilder.forName(name).build();
        stub = PaymentServiceGrpc.newBlockingStub(channel);
        when(processor.findByIdempotencyKey(any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() throws Exception {
        channel.shutdownNow().awaitTermination(1, TimeUnit.SECONDS);
        server.shutdownNow().awaitTermination(1, TimeUnit.SECONDS);
    }

    @Test
    void approveReturnsTransaction() {
        when(processor.authorize(argThat(c -> !c.decline()))).thenReturn(payment(PaymentStatus.APPROVED, null));

        PaymentResponse response = stub.initiatePayment(request(SimulationMode.APPROVE));

        assertThat(response.getStatus()).isEqualTo(com.example.grpc.payment.v1.PaymentStatus.APPROVED);
        assertThat(response.getTransactionId()).startsWith("txn_");
        assertThat(response.getFailureReason()).isEmpty();
    }

    @Test
    void declinePassesDeclineFlagAndReturnsReason() {
        when(processor.authorize(argThat(c -> c.decline())))
                .thenReturn(payment(PaymentStatus.DECLINED, "Card declined by issuer"));

        PaymentResponse response = stub.initiatePayment(request(SimulationMode.DECLINE));

        assertThat(response.getStatus()).isEqualTo(com.example.grpc.payment.v1.PaymentStatus.DECLINED);
        assertThat(response.getFailureReason()).isEqualTo("Card declined by issuer");
    }

    @Test
    void unavailableModeReturnsUnavailableWithoutPersisting() {
        assertThatThrownBy(() -> stub.initiatePayment(request(SimulationMode.SIMULATE_UNAVAILABLE)))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAVAILABLE);
                    assertThat(e.getStatus().getDescription()).contains("outage");
                });
        verify(processor, never()).authorize(any());
    }

    @Test
    void timeoutModeExceedsClientDeadlineAndPersistsNothing() throws Exception {
        assertThatThrownBy(() -> stub.withDeadlineAfter(200, TimeUnit.MILLISECONDS)
                .initiatePayment(request(SimulationMode.SIMULATE_TIMEOUT)))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.DEADLINE_EXCEEDED));

        Thread.sleep(400); // let the server notice the cancellation
        verify(processor, never()).authorize(any());
    }

    @Test
    void timeoutModeWithoutDeadlineEventuallyApproves() {
        when(processor.authorize(any())).thenReturn(payment(PaymentStatus.APPROVED, null));

        PaymentResponse response = stub.initiatePayment(request(SimulationMode.SIMULATE_TIMEOUT));

        assertThat(response.getStatus()).isEqualTo(com.example.grpc.payment.v1.PaymentStatus.APPROVED);
    }

    @Test
    void replayReturnsStoredPaymentEvenInFaultMode() {
        Payment stored = payment(PaymentStatus.APPROVED, null);
        when(processor.findByIdempotencyKey("order-1")).thenReturn(Optional.of(stored));

        PaymentResponse response = stub.initiatePayment(request(SimulationMode.SIMULATE_UNAVAILABLE));

        assertThat(response.getTransactionId()).isEqualTo(stored.getTransactionId());
        verify(processor, never()).authorize(any());
    }

    @Test
    void invalidAmountIsRejected() {
        PaymentRequest bad = request(SimulationMode.APPROVE).toBuilder().setAmount("-5").build();

        assertThatThrownBy(() -> stub.initiatePayment(bad))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
                    assertThat(e.getStatus().getDescription()).isEqualTo("amount must be positive");
                });
    }

    @Test
    void unknownPaymentStatusIsNotFound() {
        when(processor.findByOrderId("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> stub.getPaymentStatus(PaymentStatusRequest.newBuilder().setOrderId("missing").build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.NOT_FOUND));
    }

    private static PaymentRequest request(SimulationMode mode) {
        return PaymentRequest.newBuilder()
                .setOrderId("order-1")
                .setUserId("u-1001")
                .setAmount("39.98")
                .setCurrency("USD")
                .setPaymentMethodToken("tok_visa_4242")
                .setIdempotencyKey("order-1")
                .setSimulationMode(mode)
                .build();
    }

    private static Payment payment(PaymentStatus status, String reason) {
        Instant now = Instant.parse("2026-12-04T10:00:00Z");
        return Payment.builder()
                .id(UUID.randomUUID())
                .transactionId("txn_" + UUID.randomUUID())
                .orderId("order-1")
                .idempotencyKey("order-1")
                .userId("u-1001")
                .amount(new BigDecimal("39.98"))
                .currency("USD")
                .status(status)
                .failureReason(reason)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
