package com.payments.cqrs.command.exceptions;

import java.util.UUID;

/**
 * Signals that no command-side payment exists for an identifier.
 */
public class PaymentNotFoundException extends RuntimeException {

    private final UUID paymentId;

    /**
     * Creates a missing-payment failure.
     *
     * @param paymentId requested payment identifier
     */
    public PaymentNotFoundException(UUID paymentId) {
        super("Payment " + paymentId + " was not found");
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
