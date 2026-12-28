package com.example.kubernetesprobs.exceptions;

/**
 * Signals that a caller supplied a state other than UP or DOWN.
 */
public class InvalidDependencyStateException extends IllegalArgumentException {

    /**
     * Creates an invalid state exception.
     *
     * @param state rejected state value
     */
    public InvalidDependencyStateException(final String state) {
        super("Unsupported dependency state: " + state);
    }
}
