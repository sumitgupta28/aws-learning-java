package com.example.highavailabilityecommerce.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.highavailabilityecommerce.cart.dto.CartResponse;
import com.example.highavailabilityecommerce.cart.service.CartGateway;
import com.example.highavailabilityecommerce.common.ConflictException;
import com.example.highavailabilityecommerce.order.domain.Order;
import com.example.highavailabilityecommerce.order.domain.OrderStatus;
import com.example.highavailabilityecommerce.order.dto.CreateOrderRequest;
import com.example.highavailabilityecommerce.order.repository.OrderRepository;
import com.example.highavailabilityecommerce.inventory.service.InventoryGateway;
import com.example.highavailabilityecommerce.product.service.ProductCatalog;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductCatalog productCatalog;

    @Mock
    private InventoryGateway inventoryGateway;

    @Mock
    private CartGateway cartGateway;

    @Mock
    private IdempotencyService idempotencyService;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(
                orderRepository,
                productCatalog,
                inventoryGateway,
                cartGateway,
                idempotencyService,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)
        );
    }

    @Test
    void repeatedCompletedRequestReturnsOriginalOrder() {
        final UUID orderId = UUID.randomUUID();
        final Order order = Order.builder()
                .id(orderId)
                .idempotencyKey("key-1")
                .cartId("cart-1")
                .status(OrderStatus.CONFIRMED)
                .totalAmount(BigDecimal.TEN)
                .createdAt(Instant.parse("2026-01-01T00:00:00Z"))
                .updatedAt(Instant.parse("2026-01-01T00:00:00Z"))
                .build();
        when(idempotencyService.claim(any(), any())).thenReturn(Optional.of(Map.of(
                "status", AttributeValue.fromS("COMPLETED"),
                "orderId", AttributeValue.fromS(orderId.toString())
        )));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        final var response = orderService.createOrder("key-1", new CreateOrderRequest("cart-1"));

        assertThat(response.id()).isEqualTo(orderId);
        verify(productCatalog, never()).getProduct(any());
        verify(inventoryGateway, never()).reserve(any(), any(Integer.class));
        verify(cartGateway, never()).getCart(any());
    }

    @Test
    void emptyCartFailsAndReleasesClaim() {
        when(idempotencyService.claim(any(), any())).thenReturn(Optional.empty());
        when(cartGateway.getCart("cart-1")).thenReturn(
                new CartResponse("cart-1", List.of(), Instant.EPOCH, Instant.EPOCH.plusSeconds(60))
        );

        assertThatThrownBy(() -> orderService.createOrder("key-1", new CreateOrderRequest("cart-1")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("empty cart");

        verify(idempotencyService).release("key-1");
        verify(orderRepository, never()).saveAndFlush(any());
    }
}

