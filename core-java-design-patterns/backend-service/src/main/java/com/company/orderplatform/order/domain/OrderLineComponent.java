package com.company.orderplatform.order.domain;

import com.company.orderplatform.order.visitor.OrderVisitor;
import com.company.orderplatform.order.visitor.OrderTreeIterator;
import java.math.BigDecimal;
import java.util.Iterator;

/**
 * Composite contract for order items and bundles.
 */
public sealed interface OrderLineComponent permits OrderLineItem, OrderBundle {

    /**
     * Calculates the component's monetary total.
     *
     * @return monetary total
     */
    BigDecimal total();

    /**
     * Calculates aggregate weight.
     *
     * @return weight in kilograms
     */
    BigDecimal weight();

    /**
     * Accepts a visitor over this component.
     *
     * @param visitor visitor implementation
     * @return visitor result
     * @param <T> visitor result type
     */
    <T> T accept(OrderVisitor<T> visitor);

    /**
     * Creates a depth-first iterator.
     *
     * @return iterator over this component tree
     */
    default Iterator<OrderLineComponent> iterator() {
        return new OrderTreeIterator(this);
    }
}
