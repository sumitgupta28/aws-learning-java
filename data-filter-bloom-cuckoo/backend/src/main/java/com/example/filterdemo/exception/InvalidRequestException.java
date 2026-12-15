package com.example.filterdemo.exception;

/** Signals that a request violates a business-level input requirement. */
public class InvalidRequestException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message validation description
     */
    public InvalidRequestException(final String message) {
        super(message);
    }
}
