package com.company.orderplatform.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Immutable order API representation.
 *
 * @param orderId order identifier
 * @param state lifecycle state
 * @param subtotal before-discount subtotal
 * @param discount discount amount
 * @param tax tax amount
 * @param total final payable amount
 * @param paymentId payment identifier
 * @param items flattened items
 * @param createdAt creation time
 */
@Schema(description = "Order response")
public record OrderResponse(
        String orderId,
        String state,
        BigDecimal subtotal,
        BigDecimal discount,
        BigDecimal tax,
        BigDecimal total,
        String paymentId,
        List<OrderItemResponse> items,
        Instant createdAt) {

    /**
     * Defensively copies response items.
     */
    public OrderResponse {
        items = List.copyOf(items);
    }
}
