package com.company.orderplatform.order.strategy;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Selects a strategy and gates it with the promotional interpreter.
 */
@Component
public final class DiscountStrategySelector {

    private final List<DiscountStrategy> strategies;
    private final PromoRuleInterpreter interpreter = new PromoRuleInterpreter();

    /**
     * Creates the selector.
     *
     * @param strategies registered strategies
     */
    public DiscountStrategySelector(final List<DiscountStrategy> strategies) {
        this.strategies = List.copyOf(strategies);
    }

    /**
     * Selects and evaluates a discount.
     *
     * @param tier customer tier
     * @param expression promo expression
     * @param subtotal order subtotal
     * @return eligible discount amount
     */
    public BigDecimal select(final String tier, final String expression, final BigDecimal subtotal) {
        if (!interpreter.evaluate(expression, tier, subtotal)) {
            return BigDecimal.ZERO;
        }
        return strategies.stream()
                .filter(strategy -> strategy.supports(tier))
                .findFirst()
                .orElseThrow()
                .discount(subtotal);
    }
}
