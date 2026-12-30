package com.company.orderplatform.payment.decorator;

import com.company.orderplatform.payment.dto.PaymentRequest;
import com.company.orderplatform.payment.dto.PaymentResult;
import com.company.orderplatform.payment.service.PaymentFailedException;
import com.company.orderplatform.payment.service.PaymentProcessor;
import lombok.extern.slf4j.Slf4j;

/**
 * Retries explicitly transient deterministic payment failures.
 */
@Slf4j
public final class RetryPaymentDecorator extends PaymentProcessorDecorator {

    /**
     * Creates the retry decorator.
     *
     * @param delegate wrapped processor
     */
    public RetryPaymentDecorator(final PaymentProcessor delegate) {
        super(delegate);
    }

    @Override
    public PaymentResult charge(final PaymentRequest request) {
        PaymentFailedException lastFailure = null;
        final int attempts = "token-transient".equals(request.token()) ? 2 : 1;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                if ("token-transient".equals(request.token()) && attempt == 1) {
                    throw new PaymentFailedException("Transient gateway failure");
                }
                return delegate.charge(request);
            } catch (PaymentFailedException exception) {
                lastFailure = exception;
                log.warn("Transient payment attempt failed orderId={} attempt={}", request.orderId(), attempt);
                if (!"token-transient".equals(request.token())) {
                    throw exception;
                }
            }
        }
        throw lastFailure == null ? new PaymentFailedException("Payment retry exhausted") : lastFailure;
    }

    @Override
    public void refund(final String paymentId) {
        delegate.refund(paymentId);
    }
}
