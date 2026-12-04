package com.example.order.service;

import com.example.grpc.payment.v1.PaymentRequest;
import com.example.grpc.payment.v1.PaymentResponse;
import com.example.grpc.payment.v1.PaymentServiceGrpc;
import com.example.order.config.AppProperties;
import com.example.order.exceptions.PaymentCallException;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ClientStreamTracer;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.StatusRuntimeException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Blocking gRPC client for payment-service. Each call gets a fresh deadline and a stream tracer that
 * counts transport attempts, so the UI can show when the retry policy kicked in.
 */
@Slf4j
@Component
public class PaymentGrpcClient {

    private final PaymentServiceGrpc.PaymentServiceBlockingStub stub;
    private final Duration deadline;

    public PaymentGrpcClient(Channel paymentChannel, AppProperties properties) {
        this.stub = PaymentServiceGrpc.newBlockingStub(paymentChannel);
        this.deadline = properties.payment().deadline();
    }

    public PaymentOutcome initiatePayment(PaymentRequest request) {
        AtomicInteger attempts = new AtomicInteger();
        long start = System.nanoTime();
        try {
            PaymentResponse response = stub
                    .withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS)
                    .withInterceptors(new AttemptCountingInterceptor(attempts))
                    .initiatePayment(request);
            long latency = elapsedMs(start);
            log.info("Payment for order {}: {} txn={} attempts={} latencyMs={}", request.getOrderId(),
                    response.getStatus(), response.getTransactionId(), attempts.get(), latency);
            return new PaymentOutcome(response.getTransactionId(), response.getStatus(),
                    response.getFailureReason().isEmpty() ? null : response.getFailureReason(),
                    Math.max(1, attempts.get()), latency);
        } catch (StatusRuntimeException e) {
            long latency = elapsedMs(start);
            log.warn("Payment call for order {} failed: {} attempts={} latencyMs={}", request.getOrderId(),
                    e.getStatus(), attempts.get(), latency);
            throw new PaymentCallException(e.getStatus(), Math.max(1, attempts.get()), latency, e);
        }
    }

    private static long elapsedMs(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }

    /** grpc-java creates one client stream tracer per attempt (retries included). */
    private record AttemptCountingInterceptor(AtomicInteger attempts) implements ClientInterceptor {

        @Override
        public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
                MethodDescriptor<ReqT, RespT> method, CallOptions callOptions, Channel next) {
            ClientStreamTracer.Factory factory = new ClientStreamTracer.Factory() {
                @Override
                public ClientStreamTracer newClientStreamTracer(ClientStreamTracer.StreamInfo info, Metadata headers) {
                    if (!info.isTransparentRetry()) {
                        attempts.incrementAndGet();
                    }
                    return new ClientStreamTracer() {
                    };
                }
            };
            return next.newCall(method, callOptions.withStreamTracerFactory(factory));
        }
    }
}
