package com.company.orderplatform.order.service;

import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.factory.RegionalFulfillmentComponents;
import com.company.orderplatform.order.factory.RegionalFulfillmentFactorySelector;
import com.company.orderplatform.order.strategy.DiscountStrategySelector;
import java.math.BigDecimal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Applies region-specific tax and customer-selected discount strategies.
 */
@Slf4j
@Service
public final class OrderPricingService {

    private final DiscountStrategySelector discountSelector;
    private final RegionalFulfillmentFactorySelector fulfillmentSelector;

    /**
     * Creates the pricing service.
     *
     * @param discountSelector strategy selector
     * @param fulfillmentSelector abstract factory selector
     */
    public OrderPricingService(
            final DiscountStrategySelector discountSelector,
            final RegionalFulfillmentFactorySelector fulfillmentSelector) {
        this.discountSelector = discountSelector;
        this.fulfillmentSelector = fulfillmentSelector;
    }

    /**
     * Calculates and applies discount and tax.
     *
     * @param order order aggregate
     * @param customerTier customer tier
     * @param promotionExpression optional promotion expression
     */
    public void apply(
            final Order order,
            final String customerTier,
            final String promotionExpression) {
        final RegionalFulfillmentComponents fulfillment = fulfillmentSelector.select(order.region());
        final BigDecimal discount = discountSelector.select(customerTier, promotionExpression, order.subtotal());
        final BigDecimal tax = fulfillment.taxCalculator().calculate(order.subtotal().subtract(discount));
        order.applyPricing(discount, tax);
        log.debug("Order priced orderId={} route={} shipping={} total={}",
                order.orderId(), fulfillment.paymentRoute(), fulfillment.shippingMode(), order.total());
    }
}
