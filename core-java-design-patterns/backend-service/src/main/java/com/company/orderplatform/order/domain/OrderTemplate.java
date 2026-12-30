package com.company.orderplatform.order.domain;

import com.company.orderplatform.common.SnowflakeIdGenerator;
import java.util.List;

/**
 * Prototype that clones preconfigured order-line structures.
 *
 * @param name template name
 * @param prototypeLines preconfigured immutable lines
 */
public record OrderTemplate(String name, List<OrderLineComponent> prototypeLines) {

    /**
     * Defensively copies prototype lines.
     */
    public OrderTemplate {
        prototypeLines = List.copyOf(prototypeLines);
    }

    /**
     * Creates a fresh order from cloned components.
     *
     * @param idGenerator shared identifier generator
     * @param idempotencyKey checkout key
     * @param customerReference customer reference
     * @param region region
     * @return cloned pending order
     */
    public Order cloneOrder(
            final SnowflakeIdGenerator idGenerator,
            final String idempotencyKey,
            final String customerReference,
            final String region) {
        final OrderBuilder builder = new OrderBuilder(idGenerator)
                .idempotencyKey(idempotencyKey)
                .customerReference(customerReference)
                .region(region);
        prototypeLines.stream().map(this::copy).forEach(builder::addLine);
        return builder.build();
    }

    private OrderLineComponent copy(final OrderLineComponent component) {
        return switch (component) {
            case OrderLineItem item -> new OrderLineItem(item.product(), item.quantity());
            case OrderBundle bundle -> new OrderBundle(
                    bundle.name(), bundle.children().stream().map(this::copy).toList());
        };
    }
}
