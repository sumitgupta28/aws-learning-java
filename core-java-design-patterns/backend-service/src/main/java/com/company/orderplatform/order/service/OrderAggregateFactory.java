package com.company.orderplatform.order.service;

import com.company.orderplatform.common.SnowflakeIdGenerator;
import com.company.orderplatform.inventory.service.CatalogService;
import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.domain.OrderBundle;
import com.company.orderplatform.order.domain.OrderLineComponent;
import com.company.orderplatform.order.domain.OrderLineItem;
import com.company.orderplatform.order.domain.OrderTemplate;
import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import com.company.orderplatform.order.dto.OrderLineRequest;
import com.company.orderplatform.order.exception.OrderValidationException;
import org.springframework.stereotype.Component;

/**
 * Builds a prototype template and clones it into the checkout aggregate.
 */
@Component
public final class OrderAggregateFactory {

    private final SnowflakeIdGenerator idGenerator;
    private final CatalogService catalogService;

    /**
     * Creates the aggregate factory.
     *
     * @param idGenerator identifier generator
     * @param catalogService guarded catalog
     */
    public OrderAggregateFactory(
            final SnowflakeIdGenerator idGenerator,
            final CatalogService catalogService) {
        this.idGenerator = idGenerator;
        this.catalogService = catalogService;
    }

    /**
     * Converts request lines to a prototype, then clones the order.
     *
     * @param request checkout request
     * @return newly cloned pending order
     */
    public Order create(final OrderCheckoutRequest request) {
        final OrderTemplate template = new OrderTemplate(
                "checkout-" + request.region(),
                request.lines().stream().map(this::line).toList());
        return template.cloneOrder(
                idGenerator,
                request.idempotencyKey(),
                request.customerReference(),
                request.region());
    }

    private OrderLineComponent line(final OrderLineRequest line) {
        if ("ITEM".equals(line.type())) {
            return new OrderLineItem(
                    catalogService.findById(line.productId())
                            .orElseThrow(() -> new OrderValidationException("Unknown product: " + line.productId())),
                    line.quantity());
        }
        if ("BUNDLE".equals(line.type())) {
            return new OrderBundle(line.name(), line.children().stream().map(this::line).toList());
        }
        throw new OrderValidationException("Unsupported order line type: " + line.type());
    }
}
