package com.company.orderplatform.order.validation;

import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import org.springframework.stereotype.Component;

/**
 * Configures and executes the ordered validation chain.
 */
@Component
public final class OrderValidationChain {

    private final RequestValidationHandler root;

    /**
     * Wires request, inventory, and policy validation in order.
     *
     * @param requestValidation request-shape validation
     * @param inventoryValidation catalog and stock validation
     * @param fraudValidation fraud policy validation
     */
    public OrderValidationChain(
            final RequestValidationHandler requestValidation,
            final InventoryValidationHandler inventoryValidation,
            final FraudPolicyValidationHandler fraudValidation) {
        root = requestValidation;
        requestValidation.setNext(inventoryValidation).setNext(fraudValidation);
    }

    /**
     * Runs all validation handlers.
     *
     * @param request checkout request
     */
    public void validate(final OrderCheckoutRequest request) {
        root.validate(request);
    }
}
