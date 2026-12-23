package com.example.eventsourcedpayment.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * Requests cancellation of an uncaptured payment.
 *
 * @param expectedVersion expected aggregate version
 * @param reason cancellation reason
 */
public record CancelPaymentRequest(
        @Min(1) long expectedVersion,
        @NotBlank String reason
) {
}
