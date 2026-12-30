package com.company.orderplatform.order.mapper;

import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.dto.OrderResponse;
import com.company.orderplatform.order.visitor.FlattenedItemVisitor;
import org.springframework.stereotype.Component;

/**
 * Maps the internal order aggregate to immutable API records.
 */
@Component
public final class OrderMapper {

    /**
     * Maps an order to its response using the visitor.
     *
     * @param order order aggregate
     * @return immutable response
     */
    public OrderResponse toResponse(final Order order) {
        return new OrderResponse(
                order.orderId(),
                order.state().name(),
                order.subtotal(),
                order.discount(),
                order.tax(),
                order.total(),
                order.paymentId(),
                order.lines().accept(new FlattenedItemVisitor()),
                order.createdAt());
    }
}
