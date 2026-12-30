package com.company.orderplatform.order.factory;

import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.domain.OrderState;
import org.springframework.stereotype.Component;

/**
 * Creates packing-slip documents for shipped orders.
 */
@Component
public final class PackingSlipDocumentFactory implements DocumentGeneratorFactory {

    @Override
    public OrderState supportedState() {
        return OrderState.SHIPPED;
    }

    @Override
    public GeneratedDocument create(final Order order) {
        return new GeneratedDocument(
                "PACKING_SLIP",
                order.orderId(),
                "Packing slip " + order.orderId() + " lines=" + order.lines().total());
    }
}
