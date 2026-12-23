package com.example.eventsourcedpayment.exceptions;

/**
 * Signals a failure while serializing or persisting payment data.
 */
public class PersistenceException extends RuntimeException {

    /**
     * Creates a persistence failure.
     *
     * @param message human-readable description
     * @param cause underlying failure
     */
    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
