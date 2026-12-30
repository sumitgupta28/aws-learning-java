package com.company.orderplatform.order.command;

import com.company.orderplatform.payment.dto.PaymentRequest;
import com.company.orderplatform.payment.dto.PaymentResult;
import com.company.orderplatform.payment.service.PaymentProcessor;

/**
 * Charges a payment and compensates with a refund.
 */
public final class ChargePaymentCommand implements OrderCommand<PaymentResult> {

    private final PaymentProcessor paymentProcessor;
    private final PaymentRequest request;
    private PaymentResult result;

    /**
     * Creates a charge command.
     *
     * @param paymentProcessor decorated payment processor
     * @param request payment request
     */
    public ChargePaymentCommand(
            final PaymentProcessor paymentProcessor,
            final PaymentRequest request) {
        this.paymentProcessor = paymentProcessor;
        this.request = request;
    }

    @Override
    public PaymentResult execute() {
        result = paymentProcessor.charge(request);
        return result;
    }

    @Override
    public void undo() {
        if (result != null) {
            new RefundPaymentCommand(paymentProcessor, result.paymentId()).execute();
            result = null;
        }
    }
}
