package com.company.orderplatform.order.factory;

import java.math.BigDecimal;

/**
 * Region-specific tax calculation component.
 */
@FunctionalInterface
public interface TaxCalculator {

    /**
     * Calculates tax after discount.
     *
     * @param taxableAmount discounted order amount
     * @return tax amount
     */
    BigDecimal calculate(BigDecimal taxableAmount);
}
