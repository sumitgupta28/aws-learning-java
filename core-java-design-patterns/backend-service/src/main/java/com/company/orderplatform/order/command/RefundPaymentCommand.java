package com.company.orderplatform.order.command;

import com.company.orderplatform.payment.service.PaymentProcessor;

/**
 * Encapsulates an irreversible payment refund operation.
 */
public final class RefundPaymentCommand implements OrderCommand<Void> {

    private final PaymentProcessor paymentProcessor;
    private final String paymentId;

    /**
     * Creates a refund command.
     *
     * @param paymentProcessor decorated payment processor
     * @param paymentId payment identifier
     */
    public RefundPaymentCommand(final PaymentProcessor paymentProcessor, final String paymentId) {
        this.paymentProcessor = paymentProcessor;
        this.paymentId = paymentId;
    }

    @Override
    public Void execute() {
        paymentProcessor.refund(paymentId);
        return null;
    }

    @Override
    public void undo() {
        throw new IllegalStateException("A payment refund cannot be undone");
    }
}
