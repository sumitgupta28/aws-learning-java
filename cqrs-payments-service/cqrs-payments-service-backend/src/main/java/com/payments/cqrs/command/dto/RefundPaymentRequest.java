package com.payments.cqrs.command.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;

/**
 * Requests a partial or full payment refund.
 *
 * @param expectedVersion expected aggregate version
 * @param refundedCents amount refunded by this operation in minor units
 */
public record RefundPaymentRequest(
        @Schema(example = "2")
        @Positive long expectedVersion,
        @Schema(example = "2500")
        @Positive long refundedCents) {
}
