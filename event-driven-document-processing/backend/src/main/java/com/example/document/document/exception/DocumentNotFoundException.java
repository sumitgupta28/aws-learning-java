package com.example.document.document.exception;

/**
 * Raised when a requested document is not present in DynamoDB.
 */
public class DocumentNotFoundException extends RuntimeException {

    /**
     * Creates the exception for an identifier.
     *
     * @param documentId missing document identifier
     */
    public DocumentNotFoundException(final String documentId) {
        super("Document " + documentId + " was not found");
    }
}
