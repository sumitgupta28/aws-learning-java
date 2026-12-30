package com.company.orderplatform.order.validation;

import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import com.company.orderplatform.order.exception.OrderValidationException;
import org.springframework.stereotype.Component;

/**
 * Applies deterministic local fraud and payment policy checks.
 */
@Component
public final class FraudPolicyValidationHandler extends OrderValidationHandler {

    @Override
    protected void doValidate(final OrderCheckoutRequest request) {
        if ("token-fraud".equals(request.paymentToken())) {
            throw new OrderValidationException("Order rejected by fraud policy");
        }
    }
}
