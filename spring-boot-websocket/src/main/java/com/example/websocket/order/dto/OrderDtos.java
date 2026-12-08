package com.example.websocket.order.dto;

import com.example.websocket.order.domain.DeliveryOrder;
import com.example.websocket.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public final class OrderDtos {
    private OrderDtos() {}

    @Schema(description = "Request to create a delivery order")
    public record CreateOrderRequest(
            @Schema(description = "Customer name", example = "Jordan Lee")
            @NotBlank(message = "customerName is required") String customerName,
            @Schema(description = "Delivery destination", example = "Mission District, San Francisco")
            @NotBlank(message = "destination is required") String destination) {}

    @Schema(description = "Request to change an order delivery status")
    public record UpdateStatusRequest(
            @Schema(description = "New order status", example = "IN_TRANSIT") OrderStatus status) {}

    @Schema(description = "Live delivery order details")
    public record OrderResponse(
            @Schema(description = "Unique order identifier") String id,
            @Schema(description = "Customer name") String customerName,
            @Schema(description = "Delivery destination") String destination,
            @Schema(description = "Current delivery status") OrderStatus status,
            @Schema(description = "Current latitude") double latitude,
            @Schema(description = "Current longitude") double longitude,
            @Schema(description = "Delivery completion percentage") double progress,
            @Schema(description = "Assigned courier name") String courierName,
            @Schema(description = "Last update timestamp") Instant updatedAt) {
        /** Maps a delivery domain object to its API response representation. */
        public static OrderResponse from(DeliveryOrder order) {
            return new OrderResponse(order.getId(), order.getCustomerName(), order.getDestination(),
                    order.getStatus(), order.getLatitude(), order.getLongitude(), order.getProgress(),
                    order.getCourierName(), order.getUpdatedAt());
        }
    }
}
