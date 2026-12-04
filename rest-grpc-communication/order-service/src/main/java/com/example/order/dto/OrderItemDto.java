package com.example.order.dto;

import com.example.order.model.OrderItem;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Order line in both directions. {@code lineTotal} is computed by the server: it is ignored on input
 * and always set on output.
 */
public record OrderItemDto(
        @NotBlank @Size(max = 64) String productId,
        @Min(1) @Max(100) int quantity,
        @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal unitPrice,
        BigDecimal lineTotal) {

    public OrderItemDto(String productId, int quantity, BigDecimal unitPrice) {
        this(productId, quantity, unitPrice, null);
    }

    public static OrderItemDto from(OrderItem item) {
        return new OrderItemDto(item.getProductId(), item.getQuantity(), item.getUnitPrice(), item.getLineTotal());
    }
}
