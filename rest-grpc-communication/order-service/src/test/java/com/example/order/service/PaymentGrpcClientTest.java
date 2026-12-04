package com.example.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.grpc.payment.v1.PaymentRequest;
import com.example.grpc.payment.v1.PaymentResponse;
import com.example.grpc.payment.v1.PaymentServiceGrpc;
import com.example.grpc.payment.v1.PaymentStatus;
import com.example.order.config.AppProperties;
import com.example.order.config.PaymentGrpcConfig;
import com.example.order.exceptions.PaymentCallException;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Real grpc-java channel (in-process transport) with the production retry service config, against a
 * fake payment server whose behaviour per attempt is scripted by each test.
 */
class PaymentGrpcClientTest {

    private static final AppProperties.Retry RETRY =
            new AppProperties.Retry(3, Duration.ofMillis(10), Duration.ofMillis(50), 2.0);

    private Server server;
    private ManagedChannel channel;
    private final AtomicInteger serverCalls = new AtomicInteger();

    @AfterEach
    void tearDown() throws Exception {
        channel.shutdownNow().awaitTermination(1, TimeUnit.SECONDS);
        server.shutdownNow().awaitTermination(1, TimeUnit.SECONDS);
    }

    @Test
    void approvedOnFirstAttempt() throws Exception {
        PaymentGrpcClient client = start(Duration.ofSeconds(2), attempt -> ok());

        PaymentOutcome outcome = client.initiatePayment(request());

        assertThat(outcome.approved()).isTrue();
        assertThat(outcome.attempts()).isEqualTo(1);
    }

    @Test
    void unavailableIsRetriedThenSucceeds() throws Exception {
        PaymentGrpcClient client = start(Duration.ofSeconds(2), attempt -> attempt == 1 ? unavailable() : ok());

        PaymentOutcome outcome = client.initiatePayment(request());

        assertThat(outcome.approved()).isTrue();
        assertThat(outcome.attempts()).isEqualTo(2);
        assertThat(serverCalls).hasValue(2);
    }

    @Test
    void unavailableExhaustsMaxAttempts() throws Exception {
        PaymentGrpcClient client = start(Duration.ofSeconds(2), attempt -> unavailable());

        assertThatThrownBy(() -> client.initiatePayment(request()))
                .isInstanceOfSatisfying(PaymentCallException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(Status.Code.UNAVAILABLE);
                    assertThat(e.getAttempts()).isEqualTo(3);
                });
        assertThat(serverCalls).hasValue(3);
    }

    @Test
    void slowServerHitsDeadlineAndIsNotRetried() throws Exception {
        PaymentGrpcClient client = start(Duration.ofMillis(200), attempt -> {
            sleep(600);
            return ok();
        });

        assertThatThrownBy(() -> client.initiatePayment(request()))
                .isInstanceOfSatisfying(PaymentCallException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(Status.Code.DEADLINE_EXCEEDED);
                    assertThat(e.getAttempts()).isEqualTo(1);
                    assertThat(e.getLatencyMs()).isBetween(150L, 590L);
                });
    }

    @Test
    void invalidArgumentIsNotRetried() throws Exception {
        PaymentGrpcClient client = start(Duration.ofSeconds(2),
                attempt -> Status.INVALID_ARGUMENT.withDescription("amount must be positive"));

        assertThatThrownBy(() -> client.initiatePayment(request()))
                .isInstanceOfSatisfying(PaymentCallException.class,
                        e -> assertThat(e.getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT));
        assertThat(serverCalls).hasValue(1);
    }

    /** behaviour returns either a PaymentResponse or a Status to fail with. */
    private PaymentGrpcClient start(Duration deadline, IntFunction<Object> behaviour) throws Exception {
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name)
                .addService(new PaymentServiceGrpc.PaymentServiceImplBase() {
                    @Override
                    public void initiatePayment(PaymentRequest request, StreamObserver<PaymentResponse> observer) {
                        Object result = behaviour.apply(serverCalls.incrementAndGet());
                        if (result instanceof Status status) {
                            observer.onError(status.asRuntimeException());
                        } else {
                            observer.onNext((PaymentResponse) result);
                            observer.onCompleted();
                        }
                    }
                })
                .build().start();
        channel = InProcessChannelBuilder.forName(name)
                .defaultServiceConfig(PaymentGrpcConfig.retryServiceConfig(RETRY))
                .enableRetry()
                .build();
        AppProperties properties = new AppProperties(new AppProperties.Payment(deadline, RETRY),
                new AppProperties.Cors(List.of()));
        return new PaymentGrpcClient(channel, properties);
    }

    private static PaymentResponse ok() {
        return PaymentResponse.newBuilder().setTransactionId("txn_1").setStatus(PaymentStatus.APPROVED).build();
    }

    private static Status unavailable() {
        return Status.UNAVAILABLE.withDescription("Simulated downstream payment processor outage");
    }

    private static PaymentRequest request() {
        return PaymentRequest.newBuilder().setOrderId("o-1").setIdempotencyKey("o-1").build();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
