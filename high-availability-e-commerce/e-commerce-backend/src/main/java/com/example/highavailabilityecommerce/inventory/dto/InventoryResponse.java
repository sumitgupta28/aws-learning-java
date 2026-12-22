package com.example.highavailabilityecommerce.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/**
 * Public inventory state.
 */
@Schema(description = "Product stock availability")
public record InventoryResponse(
        UUID productId,
        int availableQuantity,
        Instant updatedAt
) {
}

