package com.company.orderplatform.payment.decorator;

import com.company.orderplatform.payment.service.PaymentProcessor;

/**
 * Base decorator for composable payment concerns.
 */
public abstract class PaymentProcessorDecorator implements PaymentProcessor {

    /** Wrapped payment processor. */
    protected final PaymentProcessor delegate;

    /**
     * Creates a payment decorator.
     *
     * @param delegate wrapped processor
     */
    protected PaymentProcessorDecorator(final PaymentProcessor delegate) {
        this.delegate = delegate;
    }
}
