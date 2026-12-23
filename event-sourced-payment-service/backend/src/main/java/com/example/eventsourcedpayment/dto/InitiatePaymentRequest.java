package com.example.eventsourcedpayment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/**
 * Requests creation of a payment intent.
 *
 * @param orderId source order identifier
 * @param amount payment amount
 * @param currency three-letter uppercase currency
 * @param idempotencyKey durable initiation idempotency key
 */
public record InitiatePaymentRequest(
        @Schema(example = "order-1001")
        @NotBlank String orderId,
        @Schema(example = "100.00")
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal amount,
        @Schema(example = "USD")
        @NotBlank String currency,
        @Schema(example = "init-order-1001")
        @NotBlank String idempotencyKey
) {
}
