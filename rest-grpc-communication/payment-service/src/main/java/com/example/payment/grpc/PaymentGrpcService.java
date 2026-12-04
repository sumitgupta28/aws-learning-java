package com.example.payment.grpc;

import com.example.grpc.payment.v1.PaymentRequest;
import com.example.grpc.payment.v1.PaymentResponse;
import com.example.grpc.payment.v1.PaymentServiceGrpc;
import com.example.grpc.payment.v1.PaymentStatusRequest;
import com.example.grpc.payment.v1.PaymentStatusResponse;
import com.example.grpc.payment.v1.SimulationMode;
import com.example.payment.config.AppProperties;
import com.example.payment.dto.PaymentCommand;
import com.example.payment.model.Payment;
import com.example.payment.service.PaymentProcessor;
import com.google.protobuf.Timestamp;
import io.grpc.Context;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

/**
 * gRPC adapter. Transport-level faults (timeout, unavailable) are simulated here; business outcomes
 * (approve/decline) and idempotent persistence live in {@link PaymentProcessor}.
 */
@Slf4j
@GrpcService
public class PaymentGrpcService extends PaymentServiceGrpc.PaymentServiceImplBase {

    private static final Pattern CURRENCY = Pattern.compile("[A-Z]{3}");
    private static final Duration CANCEL_POLL = Duration.ofMillis(100);

    private final PaymentProcessor processor;
    private final Duration timeoutDelay;

    public PaymentGrpcService(PaymentProcessor processor, AppProperties properties) {
        this.processor = processor;
        this.timeoutDelay = properties.simulation().timeoutDelay();
    }

    @Override
    public void initiatePayment(PaymentRequest request, StreamObserver<PaymentResponse> responseObserver) {
        try {
            PaymentCommand command = validate(request);

            // Idempotency first: a replay of an already processed order never re-runs the simulation.
            Optional<Payment> existing = processor.findByIdempotencyKey(command.idempotencyKey());
            if (existing.isPresent()) {
                log.info("Replay for idempotencyKey={}, returning stored transaction", command.idempotencyKey());
                respond(responseObserver, toResponse(existing.get()));
                return;
            }

            switch (request.getSimulationMode()) {
                case SIMULATE_UNAVAILABLE -> throw Status.UNAVAILABLE
                        .withDescription("Simulated downstream payment processor outage")
                        .asRuntimeException();
                case SIMULATE_TIMEOUT -> {
                    if (!sleepUnlessCancelled(timeoutDelay)) {
                        // Caller gave up (DEADLINE_EXCEEDED on its side): persist nothing, so no orphan charge.
                        log.warn("Order {} cancelled by client while processing, nothing persisted", command.orderId());
                        return;
                    }
                }
                default -> {
                    // APPROVE, DECLINE, UNSPECIFIED: handled by the processor
                }
            }

            respond(responseObserver, toResponse(processor.authorize(command)));
        } catch (StatusRuntimeException e) {
            log.info("InitiatePayment failed for order {}: {}", request.getOrderId(), e.getStatus());
            responseObserver.onError(e);
        } catch (RuntimeException e) {
            log.error("InitiatePayment crashed for order {}", request.getOrderId(), e);
            responseObserver.onError(Status.INTERNAL.withDescription("Payment processing failed").asRuntimeException());
        }
    }

    @Override
    public void getPaymentStatus(PaymentStatusRequest request, StreamObserver<PaymentStatusResponse> responseObserver) {
        if (request.getOrderId().isBlank()) {
            responseObserver.onError(Status.INVALID_ARGUMENT.withDescription("orderId is required").asRuntimeException());
            return;
        }
        processor.findByOrderId(request.getOrderId()).ifPresentOrElse(
                payment -> respond(responseObserver, PaymentStatusResponse.newBuilder()
                        .setOrderId(payment.getOrderId())
                        .setTransactionId(payment.getTransactionId())
                        .setStatus(toProto(payment))
                        .setAmount(payment.getAmount().toPlainString())
                        .setCurrency(payment.getCurrency())
                        .setFailureReason(nullToEmpty(payment.getFailureReason()))
                        .setProcessedAt(toTimestamp(payment.getCreatedAt()))
                        .build()),
                () -> responseObserver.onError(Status.NOT_FOUND
                        .withDescription("No payment for order " + request.getOrderId())
                        .asRuntimeException()));
    }

    private static PaymentCommand validate(PaymentRequest request) {
        require(!request.getOrderId().isBlank(), "orderId is required");
        require(!request.getUserId().isBlank(), "userId is required");
        require(!request.getIdempotencyKey().isBlank(), "idempotencyKey is required");
        require(!request.getPaymentMethodToken().isBlank(), "paymentMethodToken is required");
        require(CURRENCY.matcher(request.getCurrency()).matches(), "currency must be an ISO-4217 code");
        BigDecimal amount;
        try {
            amount = new BigDecimal(request.getAmount());
        } catch (NumberFormatException e) {
            throw invalid("amount is not a decimal: '" + request.getAmount() + "'");
        }
        require(amount.signum() > 0, "amount must be positive");
        require(request.getSimulationMode() != SimulationMode.UNRECOGNIZED, "unknown simulationMode");

        return new PaymentCommand(request.getOrderId(), request.getUserId(), amount, request.getCurrency(),
                request.getPaymentMethodToken(), request.getIdempotencyKey(),
                request.getSimulationMode() == SimulationMode.DECLINE);
    }

    /** Sleeps in small steps; returns false as soon as the call is cancelled or its deadline passes. */
    private static boolean sleepUnlessCancelled(Duration total) {
        Context context = Context.current();
        long deadline = System.nanoTime() + total.toNanos();
        try {
            while (System.nanoTime() < deadline) {
                if (context.isCancelled()) {
                    return false;
                }
                Thread.sleep(Math.min(CANCEL_POLL.toMillis(),
                        Math.max(1, (deadline - System.nanoTime()) / 1_000_000)));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        return !context.isCancelled();
    }

    private static PaymentResponse toResponse(Payment payment) {
        return PaymentResponse.newBuilder()
                .setTransactionId(payment.getTransactionId())
                .setStatus(toProto(payment))
                .setFailureReason(nullToEmpty(payment.getFailureReason()))
                .setProcessedAt(toTimestamp(payment.getCreatedAt()))
                .build();
    }

    private static com.example.grpc.payment.v1.PaymentStatus toProto(Payment payment) {
        return com.example.grpc.payment.v1.PaymentStatus.valueOf(payment.getStatus().name());
    }

    private static Timestamp toTimestamp(Instant instant) {
        return Timestamp.newBuilder().setSeconds(instant.getEpochSecond()).setNanos(instant.getNano()).build();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw invalid(message);
        }
    }

    private static StatusRuntimeException invalid(String message) {
        return Status.INVALID_ARGUMENT.withDescription(message).asRuntimeException();
    }

    private static <T> void respond(StreamObserver<T> observer, T value) {
        observer.onNext(value);
        observer.onCompleted();
    }
}
