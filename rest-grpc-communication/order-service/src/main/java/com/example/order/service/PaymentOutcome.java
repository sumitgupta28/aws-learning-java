package com.example.order.service;

import com.example.grpc.payment.v1.PaymentStatus;

/** Result of a completed InitiatePayment call (the RPC itself succeeded). */
public record PaymentOutcome(
        String transactionId,
        PaymentStatus status,
        String failureReason,
        int attempts,
        long latencyMs) {

    public boolean approved() {
        return status == PaymentStatus.APPROVED;
    }
}
