package com.company.orderplatform.order.domain;

import com.company.orderplatform.inventory.flyweight.ProductSpec;
import com.company.orderplatform.order.visitor.OrderVisitor;
import java.math.BigDecimal;

/**
 * Composite leaf representing a concrete ordered product.
 *
 * @param product shared product specification
 * @param quantity positive quantity
 */
public record OrderLineItem(ProductSpec product, int quantity) implements OrderLineComponent {

    @Override
    public BigDecimal total() {
        return product.unitPrice().multiply(BigDecimal.valueOf(quantity));
    }

    @Override
    public BigDecimal weight() {
        return product.weightKg().multiply(BigDecimal.valueOf(quantity));
    }

    @Override
    public <T> T accept(final OrderVisitor<T> visitor) {
        return visitor.visitItem(this);
    }
}
