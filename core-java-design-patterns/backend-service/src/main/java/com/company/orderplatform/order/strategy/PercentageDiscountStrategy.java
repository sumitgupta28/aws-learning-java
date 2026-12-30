package com.company.orderplatform.order.strategy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/**
 * Percentage strategy that gives VIP orders a ten-percent discount.
 */
@Component
public final class PercentageDiscountStrategy implements DiscountStrategy {

    private static final BigDecimal RATE = new BigDecimal("0.10");

    @Override
    public boolean supports(final String tier) {
        return "VIP".equalsIgnoreCase(tier);
    }

    @Override
    public BigDecimal discount(final BigDecimal subtotal) {
        return subtotal.multiply(RATE).setScale(2, RoundingMode.HALF_UP);
    }
}
