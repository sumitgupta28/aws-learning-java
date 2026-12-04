package com.example.order.dto;

import com.example.order.model.Order;
import com.example.order.model.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
        UUID orderId,
        String userId,
        OrderStatus status,
        BigDecimal totalAmount,
        String currency,
        String paymentMethodToken,
        SimulationMode simulationMode,
        String transactionId,
        String failureReason,
        Integer paymentAttempts,
        Long paymentLatencyMs,
        List<OrderItemDto> items,
        Instant createdAt,
        Instant updatedAt) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(order.getId(), order.getUserId(), order.getStatus(), order.getTotalAmount(),
                order.getCurrency(), order.getPaymentMethodToken(), order.getSimulationMode(),
                order.getTransactionId(), order.getFailureReason(), order.getPaymentAttempts(),
                order.getPaymentLatencyMs(), order.getItems().stream().map(OrderItemDto::from).toList(),
                order.getCreatedAt(), order.getUpdatedAt());
    }
}
