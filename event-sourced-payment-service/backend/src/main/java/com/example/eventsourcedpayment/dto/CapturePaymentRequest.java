package com.example.eventsourcedpayment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/**
 * Requests a full or partial payment capture.
 *
 * @param expectedVersion expected aggregate version
 * @param captureRef provider capture reference
 * @param capturedAmount amount to capture
 * @param currency request currency
 */
public record CapturePaymentRequest(
        @Min(1) long expectedVersion,
        @Schema(example = "capture-1001")
        @NotBlank String captureRef,
        @Schema(example = "40.00")
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal capturedAmount,
        @Schema(example = "USD")
        @NotBlank String currency
) {
}
