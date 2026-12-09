package com.example.order.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/** Immutable order API request and response types. */
public final class OrderDtos {
    private OrderDtos() {}

    /** Request used to create an order. */
    public record CreateOrderRequest(
            @NotBlank(message = "customerName is required") String customerName,
            @NotBlank(message = "item is required") String item) {}

    /** Returned order response. */
    public record OrderResponse(String id, String customerName, String item, String status) {}

    /** Static demo order listing. */
    public static List<OrderResponse> initialOrders() {
        return List.of(
                new OrderResponse("ORD-1001", "Alice", "Laptop", "CREATED"),
                new OrderResponse("ORD-1002", "Bob", "Keyboard", "CREATED")
        );
    }
}
