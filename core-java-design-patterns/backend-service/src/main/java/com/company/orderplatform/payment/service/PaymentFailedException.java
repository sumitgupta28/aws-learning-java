package com.company.orderplatform.payment.service;

/**
 * Signals a rejected or exhausted payment operation.
 */
public final class PaymentFailedException extends RuntimeException {

    /**
     * Creates a payment failure.
     *
     * @param message safe failure message
     */
    public PaymentFailedException(final String message) {
        super(message);
    }
}
