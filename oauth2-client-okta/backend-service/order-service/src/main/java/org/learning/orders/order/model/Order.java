package org.learning.orders.order.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable internal order data.
 *
 * @param id generated order identifier
 * @param ownerIdentity trusted identity derived from the JWT
 * @param item requested item description
 * @param quantity requested quantity
 * @param createdAt creation timestamp in UTC
 */
public record Order(UUID id, String ownerIdentity, String item, int quantity, Instant createdAt) {

  /** Validates internal order invariants. */
  public Order {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(ownerIdentity, "ownerIdentity");
    Objects.requireNonNull(item, "item");
    Objects.requireNonNull(createdAt, "createdAt");
  }
}
