package com.payments.cqrs.command.exceptions;

import java.util.UUID;

/**
 * Signals that a caller supplied a stale aggregate version.
 */
public class OptimisticConcurrencyException extends RuntimeException {

    private final UUID paymentId;

    /**
     * Creates an optimistic-concurrency failure.
     *
     * @param paymentId payment identifier
     * @param expectedVersion stale caller version
     */
    public OptimisticConcurrencyException(UUID paymentId, long expectedVersion) {
        super("Payment " + paymentId + " is newer than expected version " + expectedVersion);
        this.paymentId = paymentId;
    }

    /**
     * Returns the affected payment identifier.
     *
     * @return payment identifier
     */
    public UUID paymentId() {
        return paymentId;
    }
}
