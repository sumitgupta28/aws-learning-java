package org.learning.orders.order.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.learning.orders.order.dto.CreateOrderRequest;
import org.learning.orders.order.dto.OrderResponse;
import org.learning.orders.order.repository.InMemoryOrderRepository;
import org.springframework.security.oauth2.jwt.Jwt;

class OrderServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-10T10:15:30Z");

  private OrderService orderService;

  @BeforeEach
  void setUp() {
    orderService =
        new OrderService(
            new InMemoryOrderRepository(),
            new OrderOwnerResolver(),
            Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void createsOrderWithoutExposingOwner() {
    final OrderResponse response =
        orderService.create(
            new CreateOrderRequest("  Wireless keyboard  ", 2), jwt("first@example.com"));

    assertThat(response.id()).isNotNull();
    assertThat(response.item()).isEqualTo("Wireless keyboard");
    assertThat(response.quantity()).isEqualTo(2);
    assertThat(response.createdAt()).isEqualTo(NOW);
  }

  @Test
  void listsOnlyAuthenticatedOwnersOrders() {
    orderService.create(new CreateOrderRequest("Keyboard", 1), jwt("first@example.com"));
    orderService.create(new CreateOrderRequest("Mouse", 2), jwt("first@example.com"));
    orderService.create(new CreateOrderRequest("Monitor", 1), jwt("second@example.com"));

    final List<OrderResponse> result = orderService.list(jwt("first@example.com"));

    assertThat(result).extracting(OrderResponse::item).containsExactly("Keyboard", "Mouse");
  }

  private Jwt jwt(final String email) {
    return Jwt.withTokenValue("token")
        .header("alg", "RS256")
        .subject("subject")
        .claim("email", email)
        .issuedAt(NOW)
        .expiresAt(NOW.plusSeconds(300))
        .build();
  }
}
