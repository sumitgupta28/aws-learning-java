package org.learning.bff.order.service;

import java.util.List;
import org.learning.bff.order.dto.CreateOrderRequest;
import org.learning.bff.order.dto.OrderResponse;
import org.springframework.stereotype.Service;

/** Delegates browser order operations to the token-aware resource client. */
@Service
public class OrderProxyService {

  private final OrderRestClient orderRestClient;

  /**
   * Creates the proxy service.
   *
   * @param orderRestClient downstream REST client
   */
  public OrderProxyService(final OrderRestClient orderRestClient) {
    this.orderRestClient = orderRestClient;
  }

  /**
   * Creates an order for the current authenticated browser session.
   *
   * @param request order input
   * @return created order
   */
  public OrderResponse create(final CreateOrderRequest request) {
    return orderRestClient.create(request);
  }

  /**
   * Lists orders for the current authenticated browser session.
   *
   * @return owner-scoped orders
   */
  public List<OrderResponse> list() {
    return orderRestClient.list();
  }
}
