package com.payments.cqrs.outbox;

/**
 * Delivery lifecycle of a transactional outbox row.
 */
public enum OutboxStatus {
    /**
     * Row is eligible for relay processing.
     */
    PENDING,

    /**
     * Row was successfully projected.
     */
    PUBLISHED,

    /**
     * Row exhausted its configured retry budget.
     */
    DEAD_LETTER
}
