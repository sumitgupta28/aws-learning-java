package com.example.eventsourcedpayment.exceptions;

import java.util.UUID;

/**
 * Signals that an aggregate was modified after the caller read it.
 */
public class OptimisticConcurrencyException extends RuntimeException {

    /**
     * Creates an optimistic-concurrency failure.
     *
     * @param paymentId aggregate identifier
     * @param expectedVersion caller's version
     */
    public OptimisticConcurrencyException(UUID paymentId, long expectedVersion) {
        super("Payment " + paymentId + " was modified after expected version " + expectedVersion);
    }
}
