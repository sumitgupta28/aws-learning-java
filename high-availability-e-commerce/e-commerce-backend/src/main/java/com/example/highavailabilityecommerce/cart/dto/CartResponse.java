package com.example.highavailabilityecommerce.cart.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/**
 * Shopping cart state.
 */
@Schema(description = "Shopping cart response")
public record CartResponse(
        @Schema(example = "cart-001") String cartId,
        List<CartItem> items,
        Instant updatedAt,
        Instant expiresAt
) {
}

