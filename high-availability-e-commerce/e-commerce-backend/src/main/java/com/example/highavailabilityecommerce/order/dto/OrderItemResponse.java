package com.example.highavailabilityecommerce.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Public order line.
 */
@Schema(description = "Purchased product snapshot")
public record OrderItemResponse(
        UUID productId,
        String sku,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal
) {
}

