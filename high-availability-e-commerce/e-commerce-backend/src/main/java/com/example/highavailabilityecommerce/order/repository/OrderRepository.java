package com.example.highavailabilityecommerce.order.repository;

import com.example.highavailabilityecommerce.order.domain.Order;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides PostgreSQL access for orders.
 */
public interface OrderRepository extends JpaRepository<Order, UUID> {

    /**
     * Finds an order created by an idempotency key.
     *
     * @param idempotencyKey caller-provided key
     * @return matching order when present
     */
    Optional<Order> findByIdempotencyKey(String idempotencyKey);
}

