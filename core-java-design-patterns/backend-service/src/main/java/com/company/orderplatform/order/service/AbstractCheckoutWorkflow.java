package com.company.orderplatform.order.service;

import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import com.company.orderplatform.order.validation.OrderValidationChain;

/**
 * Template Method that fixes the invariant checkout skeleton.
 */
public abstract class AbstractCheckoutWorkflow {

    private final OrderValidationChain validationChain;
    private final OrderWorkflowMediator mediator;

    /**
     * Creates the template workflow.
     *
     * @param validationChain validation chain
     * @param mediator cross-domain mediator
     */
    protected AbstractCheckoutWorkflow(
            final OrderValidationChain validationChain,
            final OrderWorkflowMediator mediator) {
        this.validationChain = validationChain;
        this.mediator = mediator;
    }

    /**
     * Executes checkout without allowing subclasses to reorder invariant stages.
     *
     * @param request checkout request
     * @return completed order
     */
    public final Order execute(final OrderCheckoutRequest request) {
        validationChain.validate(request);
        final Order order = createOrder(request);
        priceOrder(order, request);
        beforeCoordination(order);
        final Order completed = mediator.coordinate(order, request);
        afterCompletion(completed);
        return completed;
    }

    /**
     * Creates the aggregate using a workflow-specific construction policy.
     *
     * @param request checkout request
     * @return pending order
     */
    protected abstract Order createOrder(OrderCheckoutRequest request);

    /**
     * Applies workflow-specific pricing.
     *
     * @param order pending order
     * @param request checkout request
     */
    protected abstract void priceOrder(Order order, OrderCheckoutRequest request);

    /**
     * Hook immediately before command orchestration.
     *
     * @param order priced pending order
     */
    protected void beforeCoordination(final Order order) {
    }

    /**
     * Hook after successful checkout.
     *
     * @param order paid order
     */
    protected void afterCompletion(final Order order) {
    }
}
