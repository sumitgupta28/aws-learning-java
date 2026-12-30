package org.learning.orders.order.repository;

import java.util.List;
import org.learning.orders.order.model.Order;

/** Defines owner-scoped order persistence operations. */
public sealed interface OrderRepository permits OrderRepositoryImpl {

  /**
   * Stores an order.
   *
   * @param order order to store
   * @return stored order
   */
  Order save(Order order);

  /**
   * Returns a snapshot of orders belonging to one owner.
   *
   * @param ownerIdentity owner identity
   * @return immutable defensive snapshot
   */
  List<Order> findAllByOwner(String ownerIdentity);
}
