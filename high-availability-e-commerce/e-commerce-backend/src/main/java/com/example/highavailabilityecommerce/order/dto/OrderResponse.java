package com.example.highavailabilityecommerce.order.dto;

import com.example.highavailabilityecommerce.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public order state.
 */
@Schema(description = "Order response")
public record OrderResponse(
        UUID id,
        String cartId,
        OrderStatus status,
        BigDecimal totalAmount,
        Instant createdAt,
        List<OrderItemResponse> items
) {
}

