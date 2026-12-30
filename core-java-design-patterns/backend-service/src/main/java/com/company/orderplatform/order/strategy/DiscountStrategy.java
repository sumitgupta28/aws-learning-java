package com.company.orderplatform.order.strategy;

import java.math.BigDecimal;

/**
 * Strategy contract for calculating an order discount.
 */
public sealed interface DiscountStrategy permits PercentageDiscountStrategy, FixedAmountDiscountStrategy {

    /**
     * Indicates whether this strategy handles a tier.
     *
     * @param tier customer tier
     * @return whether supported
     */
    boolean supports(String tier);

    /**
     * Calculates the discount.
     *
     * @param subtotal order subtotal
     * @return discount amount
     */
    BigDecimal discount(BigDecimal subtotal);
}
