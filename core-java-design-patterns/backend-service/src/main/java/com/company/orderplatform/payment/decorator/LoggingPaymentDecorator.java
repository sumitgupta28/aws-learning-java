package com.company.orderplatform.payment.decorator;

import com.company.orderplatform.payment.dto.PaymentRequest;
import com.company.orderplatform.payment.dto.PaymentResult;
import com.company.orderplatform.payment.service.PaymentProcessor;
import lombok.extern.slf4j.Slf4j;

/**
 * Adds contextual logging to payment operations without exposing sensitive tokens.
 */
@Slf4j
public final class LoggingPaymentDecorator extends PaymentProcessorDecorator {

    /**
     * Creates the logging decorator.
     *
     * @param delegate wrapped processor
     */
    public LoggingPaymentDecorator(final PaymentProcessor delegate) {
        super(delegate);
    }

    @Override
    public PaymentResult charge(final PaymentRequest request) {
        log.debug("Charging payment orderId={} currency={}", request.orderId(), request.currency());
        return delegate.charge(request);
    }

    @Override
    public void refund(final String paymentId) {
        log.debug("Refunding payment paymentId={}", paymentId);
        delegate.refund(paymentId);
    }
}
