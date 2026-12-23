package com.payments.cqrs.command.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/**
 * Requests idempotent payment authorization.
 *
 * @param merchantId merchant identifier
 * @param orderId source order identifier
 * @param amountCents authorized amount in minor units
 * @param currency three-letter uppercase currency
 * @param idempotencyKey durable creation idempotency key
 */
public record AuthorizePaymentRequest(
        @Schema(example = "merchant-42")
        @NotBlank String merchantId,
        @Schema(example = "order-1001")
        @NotBlank String orderId,
        @Schema(example = "12500")
        @Positive long amountCents,
        @Schema(example = "USD")
        @NotBlank
        @Pattern(regexp = "[A-Z]{3}") String currency,
        @Schema(example = "merchant-42:order-1001")
        @NotBlank String idempotencyKey) {
}
