package com.company.orderplatform.order.repository;

import com.company.orderplatform.common.InMemoryRepository;
import com.company.orderplatform.order.domain.Order;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Repository;

/**
 * Thread-safe local order repository.
 */
@Repository
public final class InMemoryOrderRepository implements InMemoryRepository<Order> {

    private final ConcurrentMap<String, Order> orders = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, String> idempotencyIndex = new ConcurrentHashMap<>();

    @Override
    public Order save(final Order order) {
        orders.put(order.orderId(), order);
        idempotencyIndex.put(order.idempotencyKey(), order.orderId());
        return order;
    }

    @Override
    public Optional<Order> findById(final String id) {
        return Optional.ofNullable(orders.get(id));
    }

    /**
     * Finds an order by replay key.
     *
     * @param key idempotency key
     * @return order or empty
     */
    public Optional<Order> findByIdempotencyKey(final String key) {
        return Optional.ofNullable(idempotencyIndex.get(key)).flatMap(this::findById);
    }
}
