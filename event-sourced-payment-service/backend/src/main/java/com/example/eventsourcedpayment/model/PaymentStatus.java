package com.example.eventsourcedpayment.model;

/**
 * Describes the current lifecycle state derived from payment events.
 */
public enum PaymentStatus {
    INITIATED,
    AUTHORIZED,
    AUTHORIZATION_FAILED,
    CAPTURED,
    PARTIALLY_REFUNDED,
    REFUNDED,
    CANCELLED
}
