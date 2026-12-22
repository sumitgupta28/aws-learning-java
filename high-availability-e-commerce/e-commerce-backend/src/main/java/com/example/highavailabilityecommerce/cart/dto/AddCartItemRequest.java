package com.example.highavailabilityecommerce.cart.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

/**
 * Request to add or replace a cart line.
 */
@Schema(description = "Add or replace a product in a cart")
public record AddCartItemRequest(
        @NotNull @Schema(example = "11111111-1111-1111-1111-111111111111") UUID productId,
        @Positive @Schema(example = "2") int quantity
) {
}

