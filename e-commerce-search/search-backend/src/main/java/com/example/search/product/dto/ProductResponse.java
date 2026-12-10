package com.example.search.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Product returned by the search endpoint.
 *
 * @param id         product id
 * @param categoryId category id
 * @param name       product name
 * @param description product description
 * @param price      unit price
 * @param tags       product tags
 * @param attributes JSONB attributes as key-value pairs
 * @param relevance  full-text rank, null when no text query was supplied
 */
@Schema(description = "A product matching the search")
public record ProductResponse(
        @Schema(description = "Product id") long id,
        @Schema(description = "Category id") int categoryId,
        @Schema(description = "Product name") String name,
        @Schema(description = "Product description") String description,
        @Schema(description = "Unit price") BigDecimal price,
        @Schema(description = "Tags") List<String> tags,
        @Schema(description = "Free-form attributes") Map<String, Object> attributes,
        @Schema(description = "ts_rank relevance, only present when q is supplied") Double relevance) {
}
