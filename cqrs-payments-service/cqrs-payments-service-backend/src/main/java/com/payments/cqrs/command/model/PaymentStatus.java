package com.payments.cqrs.command.model;

/**
 * Represents the persisted lifecycle state of a payment.
 */
public enum PaymentStatus {
    /**
     * Payment was authorized and may be captured or cancelled.
     */
    AUTHORIZED,

    /**
     * The full authorized amount was captured.
     */
    CAPTURED,

    /**
     * Only part of the captured amount was refunded.
     */
    PARTIALLY_REFUNDED,

    /**
     * The complete captured amount was refunded.
     */
    REFUNDED,

    /**
     * The authorized, uncaptured payment was cancelled.
     */
    CANCELLED
}
