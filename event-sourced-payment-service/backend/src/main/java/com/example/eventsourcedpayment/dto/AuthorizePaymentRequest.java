package com.example.eventsourcedpayment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Requests payment authorization or a simulated decline.
 *
 * @param expectedVersion expected aggregate version
 * @param authorizationRef provider authorization reference
 * @param authorizedAmount approved amount
 * @param expiresAt authorization expiry
 * @param currency request currency
 * @param simulateDecline whether to record an authorization failure
 * @param declineCode simulated provider decline code
 * @param reason simulated decline reason
 */
public record AuthorizePaymentRequest(
        @Min(1) long expectedVersion,
        @Schema(example = "auth-1001")
        String authorizationRef,
        @Schema(example = "100.00")
        @Positive @Digits(integer = 17, fraction = 2) BigDecimal authorizedAmount,
        Instant expiresAt,
        @Schema(example = "USD")
        @NotBlank String currency,
        boolean simulateDecline,
        @Schema(example = "INSUFFICIENT_FUNDS")
        String declineCode,
        @Schema(example = "Issuer declined the payment")
        String reason
) {
}
