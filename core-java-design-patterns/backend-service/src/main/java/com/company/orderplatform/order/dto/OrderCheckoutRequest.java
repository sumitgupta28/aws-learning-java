package com.company.orderplatform.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * Validated order checkout command.
 *
 * @param idempotencyKey caller-provided replay key
 * @param customerReference safe customer reference
 * @param region fulfillment region
 * @param paymentToken non-sensitive demonstration gateway token
 * @param customerTier discount tier
 * @param promotionExpression optional promotion expression
 * @param lines item and bundle tree
 */
@Schema(description = "Create-order request")
public record OrderCheckoutRequest(
        @Schema(example = "checkout-123") @NotBlank String idempotencyKey,
        @Schema(example = "customer-demo") @NotBlank String customerReference,
        @Schema(example = "US") @NotBlank String region,
        @Schema(example = "token-approved") @NotBlank String paymentToken,
        @Schema(example = "VIP") String customerTier,
        @Schema(example = "VIP AND SUBTOTAL_GE 100") String promotionExpression,
        @Valid @NotEmpty List<OrderLineRequest> lines) {

    /**
     * Copies recursively normalized request lines.
     */
    public OrderCheckoutRequest {
        lines = lines == null ? List.of() : List.copyOf(lines);
        customerTier = customerTier == null ? "STANDARD" : customerTier;
        promotionExpression = promotionExpression == null ? "" : promotionExpression;
    }
}
