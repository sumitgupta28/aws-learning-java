package com.company.orderplatform.order.domain;

import com.company.orderplatform.order.visitor.OrderVisitor;
import java.math.BigDecimal;
import java.util.List;

/**
 * Composite node containing nested items or bundles.
 *
 * @param name display name
 * @param children nested components
 */
public record OrderBundle(String name, List<OrderLineComponent> children) implements OrderLineComponent {

    /**
     * Defensively copies child components.
     */
    public OrderBundle {
        children = List.copyOf(children);
    }

    @Override
    public BigDecimal total() {
        return children.stream().map(OrderLineComponent::total).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    public BigDecimal weight() {
        return children.stream().map(OrderLineComponent::weight).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    public <T> T accept(final OrderVisitor<T> visitor) {
        return visitor.visitBundle(this);
    }
}
