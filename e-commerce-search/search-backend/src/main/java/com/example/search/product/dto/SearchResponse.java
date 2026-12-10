package com.example.search.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Search result envelope.
 *
 * @param total number of matching products
 * @param items matching products
 */
@Schema(description = "Search results")
public record SearchResponse(
        @Schema(description = "Number of matches") int total,
        @Schema(description = "Matching products") List<ProductResponse> items) {
}
