package com.company.orderplatform.order.visitor;

import com.company.orderplatform.order.domain.OrderBundle;
import com.company.orderplatform.order.domain.OrderLineItem;
import com.company.orderplatform.order.dto.OrderItemResponse;
import java.util.List;

/**
 * Converts an item tree into flattened API items.
 */
public final class FlattenedItemVisitor implements OrderVisitor<List<OrderItemResponse>> {

    @Override
    public List<OrderItemResponse> visitItem(final OrderLineItem item) {
        return List.of(new OrderItemResponse(
                item.product().productId(),
                item.quantity(),
                item.product().unitPrice(),
                item.total()));
    }

    @Override
    public List<OrderItemResponse> visitBundle(final OrderBundle bundle) {
        return bundle.children().stream()
                .flatMap(child -> {
                    final List<OrderItemResponse> result = child.accept(this);
                    return result.stream();
                })
                .toList();
    }
}
