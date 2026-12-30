package com.company.orderplatform.order.validation;

import com.company.orderplatform.order.dto.OrderCheckoutRequest;

/**
 * Chain-of-responsibility stage for order validation.
 */
public abstract class OrderValidationHandler {

    private OrderValidationHandler next;

    /**
     * Links the next handler.
     *
     * @param nextHandler next validation stage
     * @return next handler for fluent chaining
     */
    public final OrderValidationHandler setNext(final OrderValidationHandler nextHandler) {
        next = nextHandler;
        return nextHandler;
    }

    /**
     * Runs this stage and continues the chain.
     *
     * @param request checkout request
     */
    public final void validate(final OrderCheckoutRequest request) {
        doValidate(request);
        if (next != null) {
            next.validate(request);
        }
    }

    /**
     * Implements one validation responsibility.
     *
     * @param request checkout request
     */
    protected abstract void doValidate(OrderCheckoutRequest request);
}
