package com.company.orderplatform.payment.service;

import com.company.orderplatform.payment.dto.PaymentRequest;
import com.company.orderplatform.payment.dto.PaymentResult;

/**
 * Payment contract shared by core processors and decorators.
 */
public interface PaymentProcessor {

    /**
     * Charges a payment.
     *
     * @param request payment request
     * @return payment result
     */
    PaymentResult charge(PaymentRequest request);

    /**
     * Refunds a payment.
     *
     * @param paymentId payment identifier
     */
    void refund(String paymentId);
}
