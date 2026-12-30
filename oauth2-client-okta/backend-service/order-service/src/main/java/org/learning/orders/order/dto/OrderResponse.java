package org.learning.orders.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import org.learning.orders.order.model.Order;

/**
 * Public order representation. The owner identity is deliberately omitted.
 *
 * @param id generated identifier
 * @param item item description
 * @param quantity requested quantity
 * @param createdAt creation timestamp
 */
public record OrderResponse(
    @Schema(example = "4f0d6d0e-bc9c-4f39-bc72-6f6a9d66d9b8") UUID id,
    @Schema(example = "Wireless keyboard") String item,
    @Schema(example = "2") int quantity,
    @Schema(example = "2026-01-01T12:00:00Z") Instant createdAt) {

  /**
   * Maps an internal order to its public representation.
   *
   * @param order internal order
   * @return public representation
   */
  public static OrderResponse from(final Order order) {
    return new OrderResponse(order.id(), order.item(), order.quantity(), order.createdAt());
  }
}
