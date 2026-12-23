package com.payments.cqrs.query.exceptions;

/**
 * Signals a malformed, tampered, or merchant-mismatched pagination cursor.
 */
public class InvalidCursorException extends RuntimeException {

    /**
     * Creates an invalid-cursor failure.
     *
     * @param message safe validation message
     */
    public InvalidCursorException(String message) {
        super(message);
    }

    /**
     * Creates an invalid-cursor failure.
     *
     * @param message safe validation message
     * @param cause decode or signature failure
     */
    public InvalidCursorException(String message, Throwable cause) {
        super(message, cause);
    }
}
