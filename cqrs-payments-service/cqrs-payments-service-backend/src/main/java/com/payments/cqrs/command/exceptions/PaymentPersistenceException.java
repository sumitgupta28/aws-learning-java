package com.payments.cqrs.command.exceptions;

/**
 * Signals that command-side persistence could not be completed.
 */
public class PaymentPersistenceException extends RuntimeException {

    /**
     * Creates a persistence failure.
     *
     * @param message failure description
     * @param cause original failure
     */
    public PaymentPersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
