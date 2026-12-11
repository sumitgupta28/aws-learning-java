package com.example.quickbite.exception;

/** Thrown when a requested resource does not exist. */
public class NotFoundException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message description of what was not found
     */
    public NotFoundException(final String message) {
        super(message);
    }
}
