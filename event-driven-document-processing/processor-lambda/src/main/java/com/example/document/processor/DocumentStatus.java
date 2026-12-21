package com.example.document.processor;

/**
 * DynamoDB processing lifecycle values shared with the Phase 2 backend.
 */
public enum DocumentStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED
}
