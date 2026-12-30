package com.company.orderplatform.order.service;

import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import com.company.orderplatform.order.validation.OrderValidationChain;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Standard template-method specialization for REST checkouts.
 */
@Slf4j
@Service
public final class StandardCheckoutWorkflow extends AbstractCheckoutWorkflow {

    private final OrderAggregateFactory aggregateFactory;
    private final OrderPricingService pricingService;

    /**
     * Creates the standard workflow.
     *
     * @param validationChain validation chain
     * @param mediator workflow mediator
     * @param aggregateFactory aggregate and prototype factory
     * @param pricingService pricing service
     */
    public StandardCheckoutWorkflow(
            final OrderValidationChain validationChain,
            final OrderWorkflowMediator mediator,
            final OrderAggregateFactory aggregateFactory,
            final OrderPricingService pricingService) {
        super(validationChain, mediator);
        this.aggregateFactory = aggregateFactory;
        this.pricingService = pricingService;
    }

    @Override
    protected Order createOrder(final OrderCheckoutRequest request) {
        return aggregateFactory.create(request);
    }

    @Override
    protected void priceOrder(final Order order, final OrderCheckoutRequest request) {
        pricingService.apply(order, request.customerTier(), request.promotionExpression());
    }

    @Override
    protected void afterCompletion(final Order order) {
        log.info("Checkout workflow completed orderId={}", order.orderId());
    }
}
