package com.example.highavailabilityecommerce.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Public product details.
 */
@Schema(description = "Product catalog and availability response")
public record ProductResponse(
        @Schema(example = "11111111-1111-1111-1111-111111111111") UUID id,
        @Schema(example = "COFFEE-250") String sku,
        @Schema(example = "Highland Coffee 250g") String name,
        @Schema(example = "12.50") BigDecimal unitPrice,
        @Schema(example = "100") int availableQuantity
) {
}

