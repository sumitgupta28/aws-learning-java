package com.company.orderplatform.order.visitor;

import com.company.orderplatform.order.domain.OrderBundle;
import com.company.orderplatform.order.domain.OrderLineItem;
import java.util.HashMap;
import java.util.Map;

/**
 * Aggregates quantities by product without exposing composite collections.
 */
public final class InventoryQuantityVisitor implements OrderVisitor<Map<String, Integer>> {

    @Override
    public Map<String, Integer> visitItem(final OrderLineItem item) {
        return Map.of(item.product().productId(), item.quantity());
    }

    @Override
    public Map<String, Integer> visitBundle(final OrderBundle bundle) {
        final Map<String, Integer> quantities = new HashMap<>();
        bundle.children().forEach(child -> child.accept(this)
                .forEach((productId, quantity) -> quantities.merge(productId, quantity, Integer::sum)));
        return Map.copyOf(quantities);
    }
}
