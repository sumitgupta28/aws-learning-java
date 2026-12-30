package org.learning.orders.order.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.learning.orders.order.model.Order;
import org.springframework.stereotype.Repository;

/** Thread-safe, process-local order repository used by the learning stack. */
@Repository
public class InMemoryOrderRepository implements OrderRepository {

  private final ConcurrentMap<String, List<Order>> ordersByOwner = new ConcurrentHashMap<>();

  @Override
  public Order save(final Order order) {
    ordersByOwner.compute(
        order.ownerIdentity(),
        (owner, currentOrders) -> {
          final List<Order> updatedOrders =
              currentOrders == null ? new ArrayList<>() : new ArrayList<>(currentOrders);
          updatedOrders.add(order);
          return List.copyOf(updatedOrders);
        });
    return order;
  }

  @Override
  public List<Order> findAllByOwner(final String ownerIdentity) {
    return List.copyOf(ordersByOwner.getOrDefault(ownerIdentity, List.of()));
  }
}
