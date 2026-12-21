package com.example.document.document.exception;

/**
 * Raised when upload metadata violates document constraints.
 */
public class InvalidDocumentException extends RuntimeException {

    /**
     * Creates the exception with a client-safe explanation.
     *
     * @param message validation explanation
     */
    public InvalidDocumentException(final String message) {
        super(message);
    }
}
