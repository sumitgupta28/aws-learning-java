package com.example.order.exceptions;

import io.grpc.Status;
import lombok.Getter;

/** The InitiatePayment RPC failed at the gRPC level (after any retries). */
@Getter
public class PaymentCallException extends RuntimeException {

    private final Status.Code code;
    private final int attempts;
    private final long latencyMs;

    public PaymentCallException(Status status, int attempts, long latencyMs, Throwable cause) {
        super(status.getCode() + (status.getDescription() == null ? "" : ": " + status.getDescription()), cause);
        this.code = status.getCode();
        this.attempts = attempts;
        this.latencyMs = latencyMs;
    }
}
