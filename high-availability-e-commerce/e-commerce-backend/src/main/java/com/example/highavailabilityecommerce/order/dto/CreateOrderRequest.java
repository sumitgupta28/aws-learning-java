package com.example.highavailabilityecommerce.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * Request to convert a shopping cart into an order.
 */
@Schema(description = "Create an order from a shopping cart")
public record CreateOrderRequest(
        @NotBlank @Schema(example = "cart-001") String cartId
) {
}

