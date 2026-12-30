package com.company.orderplatform.payment.adapter;

import com.company.orderplatform.order.domain.Order;

/**
 * Domain-facing ERP publishing contract.
 */
public interface OrderErpPublisher {

    /**
     * Publishes an order.
     *
     * @param order order aggregate
     */
    void publish(Order order);
}
