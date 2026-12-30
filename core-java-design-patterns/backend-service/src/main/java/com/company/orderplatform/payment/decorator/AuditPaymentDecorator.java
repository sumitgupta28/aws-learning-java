package com.company.orderplatform.payment.decorator;

import com.company.orderplatform.payment.dto.PaymentRequest;
import com.company.orderplatform.payment.dto.PaymentResult;
import com.company.orderplatform.payment.service.PaymentProcessor;
import lombok.extern.slf4j.Slf4j;

/**
 * Records a non-sensitive audit trace for payment actions.
 */
@Slf4j
public final class AuditPaymentDecorator extends PaymentProcessorDecorator {

    /**
     * Creates the audit decorator.
     *
     * @param delegate wrapped processor
     */
    public AuditPaymentDecorator(final PaymentProcessor delegate) {
        super(delegate);
    }

    @Override
    public PaymentResult charge(final PaymentRequest request) {
        log.info("Payment audit action=charge orderId={} amount={} currency={}",
                request.orderId(), request.amount(), request.currency());
        return delegate.charge(request);
    }

    @Override
    public void refund(final String paymentId) {
        log.info("Payment audit action=refund paymentId={}", paymentId);
        delegate.refund(paymentId);
    }
}
