package com.company.orderplatform.order.visitor;

import com.company.orderplatform.order.domain.OrderBundle;
import com.company.orderplatform.order.domain.OrderLineItem;

/**
 * Visits order-line variants without changing their classes.
 *
 * @param <T> visitor result type
 */
public interface OrderVisitor<T> {

    /**
     * Visits an item leaf.
     *
     * @param item item leaf
     * @return result
     */
    T visitItem(OrderLineItem item);

    /**
     * Visits a bundle composite.
     *
     * @param bundle bundle composite
     * @return result
     */
    T visitBundle(OrderBundle bundle);
}
