package com.company.orderplatform.order.exception;

/**
 * Signals invalid order input or an unavailable business condition.
 */
public final class OrderValidationException extends RuntimeException {

    /**
     * Creates an order validation failure.
     *
     * @param message safe failure message
     */
    public OrderValidationException(final String message) {
        super(message);
    }
}
