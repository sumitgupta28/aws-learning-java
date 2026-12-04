package com.example.order.exceptions;

import io.grpc.Status;
import java.util.UUID;
import lombok.Getter;

/**
 * Payment did not succeed; the order is already persisted as FAILED. {@code grpcCode} is {@code null}
 * for a business decline (the RPC itself returned OK with status DECLINED/FAILED).
 */
@Getter
public class PaymentProcessingException extends RuntimeException {

    private final UUID orderId;
    private final Status.Code grpcCode;
    private final int attempts;
    private final long latencyMs;

    public PaymentProcessingException(UUID orderId, String message, Status.Code grpcCode, int attempts, long latencyMs) {
        super(message);
        this.orderId = orderId;
        this.grpcCode = grpcCode;
        this.attempts = attempts;
        this.latencyMs = latencyMs;
    }

    public boolean declined() {
        return grpcCode == null;
    }
}
