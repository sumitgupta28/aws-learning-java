package com.example.eventsourcedpayment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/**
 * Requests a full or partial payment refund.
 *
 * @param expectedVersion expected aggregate version
 * @param refundRef provider refund reference
 * @param refundedAmount amount to refund
 * @param currency request currency
 * @param reason refund reason
 */
public record RefundPaymentRequest(
        @Min(1) long expectedVersion,
        @Schema(example = "refund-1001")
        @NotBlank String refundRef,
        @Schema(example = "20.00")
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal refundedAmount,
        @Schema(example = "USD")
        @NotBlank String currency,
        @NotBlank String reason
) {
}
