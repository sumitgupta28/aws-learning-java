package com.example.quickbite.exception;

/** Thrown when a one-time code is wrong or has expired. */
public class InvalidCodeException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message reason the code was rejected
     */
    public InvalidCodeException(final String message) {
        super(message);
    }
}
