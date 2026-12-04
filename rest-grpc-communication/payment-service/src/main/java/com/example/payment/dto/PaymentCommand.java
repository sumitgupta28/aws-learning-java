package com.example.payment.dto;

import java.math.BigDecimal;

/** Validated, transport-agnostic payment request. */
public record PaymentCommand(
        String orderId,
        String userId,
        BigDecimal amount,
        String currency,
        String paymentMethodToken,
        String idempotencyKey,
        boolean decline) {
}
