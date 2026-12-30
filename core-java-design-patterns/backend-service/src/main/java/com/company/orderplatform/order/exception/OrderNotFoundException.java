package com.company.orderplatform.order.exception;

/**
 * Signals a lookup for an unknown order.
 */
public final class OrderNotFoundException extends RuntimeException {

    /**
     * Creates a not-found failure.
     *
     * @param orderId unknown order identifier
     */
    public OrderNotFoundException(final String orderId) {
        super("Order not found: " + orderId);
    }
}
