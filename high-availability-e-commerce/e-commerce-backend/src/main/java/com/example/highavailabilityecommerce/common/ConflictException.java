package com.example.highavailabilityecommerce.common;

/**
 * Indicates a request conflict with current state.
 */
public class ConflictException extends RuntimeException {

    /**
     * Creates a conflict exception.
     *
     * @param message useful error message
     */
    public ConflictException(final String message) {
        super(message);
    }
}

