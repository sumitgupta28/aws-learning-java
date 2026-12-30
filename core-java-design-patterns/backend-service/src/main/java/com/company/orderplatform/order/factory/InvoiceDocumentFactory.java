package com.company.orderplatform.order.factory;

import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.domain.OrderState;
import org.springframework.stereotype.Component;

/**
 * Creates invoice documents for paid orders.
 */
@Component
public final class InvoiceDocumentFactory implements DocumentGeneratorFactory {

    @Override
    public OrderState supportedState() {
        return OrderState.PAID;
    }

    @Override
    public GeneratedDocument create(final Order order) {
        return new GeneratedDocument(
                "INVOICE",
                order.orderId(),
                "Invoice " + order.orderId() + " total=" + order.total());
    }
}
