package org.learning.orders.order.service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.learning.orders.order.dto.CreateOrderRequest;
import org.learning.orders.order.dto.OrderResponse;
import org.learning.orders.order.model.Order;
import org.learning.orders.order.repository.OrderRepository;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

/** Owns order creation and owner-scoped retrieval. */
@Service
public class OrderService {

  private final OrderRepository orderRepository;
  private final OrderOwnerResolver ownerResolver;
  private final Clock clock;

  /**
   * Creates the order service.
   *
   * @param orderRepository order persistence abstraction
   * @param ownerResolver JWT owner resolver
   * @param clock UTC-compatible clock
   */
  public OrderService(
      final OrderRepository orderRepository,
      final OrderOwnerResolver ownerResolver,
      final Clock clock) {
    this.orderRepository = orderRepository;
    this.ownerResolver = ownerResolver;
    this.clock = clock;
  }

  /**
   * Creates an order for the authenticated principal.
   *
   * @param request validated order request
   * @param jwt authenticated token
   * @return created order
   */
  public OrderResponse create(final CreateOrderRequest request, final Jwt jwt) {
    final String ownerIdentity = ownerResolver.resolve(jwt);
    final Order order =
        new Order(
            UUID.randomUUID(),
            ownerIdentity,
            request.item().trim(),
            request.quantity(),
            clock.instant());
    return OrderResponse.from(orderRepository.save(order));
  }

  /**
   * Lists only orders owned by the authenticated principal.
   *
   * @param jwt authenticated token
   * @return owner-scoped order snapshot
   */
  public List<OrderResponse> list(final Jwt jwt) {
    return orderRepository.findAllByOwner(ownerResolver.resolve(jwt)).stream()
        .map(OrderResponse::from)
        .toList();
  }
}
