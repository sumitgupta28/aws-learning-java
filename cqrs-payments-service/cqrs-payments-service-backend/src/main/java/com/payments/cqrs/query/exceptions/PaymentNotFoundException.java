package com.payments.cqrs.query.exceptions;

import java.util.UUID;

/**
 * Signals that a projected payment is not currently available.
 */
public class PaymentNotFoundException extends RuntimeException {

    private final UUID paymentId;

    /**
     * Creates a projected-payment miss.
     *
     * @param paymentId requested payment identifier
     */
    public PaymentNotFoundException(UUID paymentId) {
        super("Projected payment " + paymentId + " was not found");
        this.paymentId = paymentId;
    }

    /**
     * Returns the missing payment identifier.
     *
     * @return payment identifier
     */
    public UUID paymentId() {
        return paymentId;
    }
}
