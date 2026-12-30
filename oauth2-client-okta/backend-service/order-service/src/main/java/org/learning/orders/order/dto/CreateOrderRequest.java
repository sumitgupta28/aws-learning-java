package org.learning.orders.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request to create an order.
 *
 * @param item item description
 * @param quantity requested quantity
 */
public record CreateOrderRequest(
    @Schema(description = "Item to order", example = "Wireless keyboard") @NotBlank @Size(max = 120)
        String item,
    @Schema(description = "Number of items", example = "2", minimum = "1", maximum = "100")
        @Min(1)
        @Max(100)
        int quantity) {}
