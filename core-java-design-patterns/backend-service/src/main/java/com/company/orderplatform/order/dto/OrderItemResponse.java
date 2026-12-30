package com.company.orderplatform.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * Flattened item included in order responses.
 *
 * @param productId product identifier
 * @param quantity requested quantity
 * @param unitPrice selling unit price
 * @param lineTotal total for the line
 */
@Schema(description = "Flattened order item")
public record OrderItemResponse(
        @Schema(example = "SKU-BOOK") String productId,
        @Schema(example = "2") int quantity,
        @Schema(example = "24.99") BigDecimal unitPrice,
        @Schema(example = "49.98") BigDecimal lineTotal) {
}
