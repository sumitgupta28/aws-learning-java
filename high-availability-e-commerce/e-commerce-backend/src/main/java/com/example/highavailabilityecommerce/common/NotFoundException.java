package com.example.highavailabilityecommerce.common;

/**
 * Indicates that a requested resource does not exist.
 */
public class NotFoundException extends RuntimeException {

    /**
     * Creates a not-found exception.
     *
     * @param message useful error message
     */
    public NotFoundException(final String message) {
        super(message);
    }
}

