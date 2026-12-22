package com.example.highavailabilityecommerce.cart.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

/**
 * Product selection stored in a shopping cart.
 */
@Schema(description = "Shopping cart line")
public record CartItem(
        @Schema(example = "11111111-1111-1111-1111-111111111111") UUID productId,
        @Positive @Schema(example = "2") int quantity
) {
}

