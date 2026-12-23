package com.example.eventsourcedpayment.exceptions;

import java.util.UUID;

/**
 * Signals that a payment aggregate or event stream does not exist.
 */
public class PaymentNotFoundException extends RuntimeException {

    /**
     * Creates a missing-payment failure.
     *
     * @param paymentId missing payment identifier
     */
    public PaymentNotFoundException(UUID paymentId) {
        super("Payment " + paymentId + " was not found");
    }
}
