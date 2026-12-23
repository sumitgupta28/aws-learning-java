package com.example.eventsourcedpayment.model;

/**
 * Delivery lifecycle states for transactional outbox rows.
 */
public enum OutboxStatus {
    PENDING,
    PUBLISHED,
    FAILED
}
