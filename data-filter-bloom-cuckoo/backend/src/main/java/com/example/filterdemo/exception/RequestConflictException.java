package com.example.filterdemo.exception;

/** Signals that a valid request conflicts with current in-memory state. */
public class RequestConflictException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message conflict description
     */
    public RequestConflictException(final String message) {
        super(message);
    }
}
