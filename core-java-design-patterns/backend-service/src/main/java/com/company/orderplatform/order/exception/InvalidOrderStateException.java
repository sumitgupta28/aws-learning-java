package com.company.orderplatform.order.exception;

/**
 * Signals an order lifecycle transition that is not permitted.
 */
public final class InvalidOrderStateException extends RuntimeException {

    /**
     * Creates an invalid transition failure.
     *
     * @param message failure description
     */
    public InvalidOrderStateException(final String message) {
        super(message);
    }
}
