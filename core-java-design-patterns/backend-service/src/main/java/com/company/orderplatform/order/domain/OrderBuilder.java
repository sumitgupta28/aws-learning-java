package com.company.orderplatform.order.domain;

import com.company.orderplatform.common.SnowflakeIdGenerator;
import com.company.orderplatform.order.exception.OrderValidationException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Builds a validated complex order aggregate step by step.
 */
public final class OrderBuilder {

    private final SnowflakeIdGenerator idGenerator;
    private final List<OrderLineComponent> lines = new ArrayList<>();
    private String idempotencyKey;
    private String customerReference;
    private String region;

    /**
     * Creates a builder with the shared identifier generator.
     *
     * @param idGenerator identifier generator
     */
    public OrderBuilder(final SnowflakeIdGenerator idGenerator) {
        this.idGenerator = Objects.requireNonNull(idGenerator);
    }

    /**
     * Adds an order component.
     *
     * @param line item or bundle
     * @return this builder
     */
    public OrderBuilder addLine(final OrderLineComponent line) {
        lines.add(Objects.requireNonNull(line));
        return this;
    }

    /**
     * Sets checkout identity metadata.
     *
     * @param key checkout replay key
     * @return this builder
     */
    public OrderBuilder idempotencyKey(final String key) {
        idempotencyKey = key;
        return this;
    }

    /**
     * Sets the customer reference.
     *
     * @param reference safe reference
     * @return this builder
     */
    public OrderBuilder customerReference(final String reference) {
        customerReference = reference;
        return this;
    }

    /**
     * Sets the fulfillment region.
     *
     * @param orderRegion region code
     * @return this builder
     */
    public OrderBuilder region(final String orderRegion) {
        region = orderRegion;
        return this;
    }

    /**
     * Validates and constructs the aggregate.
     *
     * @return completed pending order
     */
    public Order build() {
        if (idempotencyKey == null || idempotencyKey.isBlank()
                || customerReference == null || customerReference.isBlank()
                || region == null || region.isBlank() || lines.isEmpty()) {
            throw new OrderValidationException("Incomplete order cannot be built");
        }
        final OrderBundle root = new OrderBundle("order", List.copyOf(lines));
        if (root.total().signum() <= 0) {
            throw new OrderValidationException("Order total must be greater than zero");
        }
        return new Order(
                idGenerator.generate("ORD"),
                idempotencyKey,
                customerReference,
                region,
                root,
                root.total(),
                Instant.now());
    }
}
