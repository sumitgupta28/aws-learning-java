package com.example.highavailabilityecommerce.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Administrative stock update.
 */
@Schema(description = "Replace available inventory")
public record UpdateInventoryRequest(
        @PositiveOrZero @Schema(example = "100") int availableQuantity
) {
}

