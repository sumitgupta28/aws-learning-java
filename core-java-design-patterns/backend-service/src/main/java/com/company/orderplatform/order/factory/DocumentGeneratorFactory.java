package com.company.orderplatform.order.factory;

import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.domain.OrderState;

/**
 * Factory Method contract for state-appropriate order documents.
 */
public interface DocumentGeneratorFactory {

    /**
     * Reports the state handled by this factory.
     *
     * @return supported state
     */
    OrderState supportedState();

    /**
     * Creates a document for an order.
     *
     * @param order completed order
     * @return generated document
     */
    GeneratedDocument create(Order order);
}
