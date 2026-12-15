package com.example.filterdemo.exception;

/** Signals that a requested in-memory resource does not exist. */
public class ResourceNotFoundException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message missing-resource description
     */
    public ResourceNotFoundException(final String message) {
        super(message);
    }
}
