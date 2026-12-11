package com.example.quickbite.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

/**
 * Payload for placing an order.
 *
 * @param userId         ordering user
 * @param restaurantName restaurant name
 * @param items          ordered items
 * @param total          order total
 */
@Schema(description = "Place an order")
public record PlaceOrderRequest(
        @Schema(example = "user_123") @NotBlank String userId,
        @Schema(example = "Tonkotsu Allen Ramen") @NotBlank String restaurantName,
        @NotEmpty List<String> items,
        @Schema(example = "24.50") @NotNull @Positive Double total) {
}
