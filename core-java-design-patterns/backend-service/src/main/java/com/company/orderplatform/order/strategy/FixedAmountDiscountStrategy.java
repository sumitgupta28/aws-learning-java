package com.company.orderplatform.order.strategy;

import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Fixed-amount strategy representing the zero-dollar standard-customer discount.
 */
@Component
public final class FixedAmountDiscountStrategy implements DiscountStrategy {

    private static final BigDecimal AMOUNT = BigDecimal.ZERO;

    @Override
    public boolean supports(final String tier) {
        return !"VIP".equalsIgnoreCase(tier);
    }

    @Override
    public BigDecimal discount(final BigDecimal subtotal) {
        return AMOUNT.min(subtotal);
    }
}
