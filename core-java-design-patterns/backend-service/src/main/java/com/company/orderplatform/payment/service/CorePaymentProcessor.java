package com.company.orderplatform.payment.service;

import com.company.orderplatform.common.SnowflakeIdGenerator;
import com.company.orderplatform.payment.dto.PaymentRequest;
import com.company.orderplatform.payment.dto.PaymentResult;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Deterministic in-process payment gateway.
 */
@Slf4j
@Service
public final class CorePaymentProcessor implements PaymentProcessor {

    private final SnowflakeIdGenerator idGenerator;
    private final Set<String> payments = ConcurrentHashMap.newKeySet();

    /**
     * Creates the core processor.
     *
     * @param idGenerator shared identifier generator
     */
    public CorePaymentProcessor(final SnowflakeIdGenerator idGenerator) {
        this.idGenerator = idGenerator;
    }

    @Override
    public PaymentResult charge(final PaymentRequest request) {
        if ("token-declined".equals(request.token())) {
            throw new PaymentFailedException("Payment was declined");
        }
        final String paymentId = idGenerator.generate("PAY");
        payments.add(paymentId);
        log.info("Payment charged orderId={} paymentId={}", request.orderId(), paymentId);
        return new PaymentResult(paymentId, request.orderId(), request.amount(), request.currency());
    }

    @Override
    public void refund(final String paymentId) {
        if (!payments.remove(paymentId)) {
            throw new PaymentFailedException("Payment cannot be refunded");
        }
        log.info("Payment refunded paymentId={}", paymentId);
    }
}
