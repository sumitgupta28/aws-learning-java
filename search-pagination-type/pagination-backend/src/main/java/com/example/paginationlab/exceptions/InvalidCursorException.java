package com.example.paginationlab.exceptions;

/**
 * Raised when an opaque pagination cursor is malformed, expired, or has an invalid signature.
 */
public class InvalidCursorException extends RuntimeException {

    /**
     * Creates an invalid cursor error.
     *
     * @param message client-safe failure reason
     * @param cause underlying parsing or cryptography failure
     */
    public InvalidCursorException(final String message, final Throwable cause) {
        super(message, cause);
    }

    /**
     * Creates an invalid cursor error.
     *
     * @param message client-safe failure reason
     */
    public InvalidCursorException(final String message) {
        super(message);
    }
}
