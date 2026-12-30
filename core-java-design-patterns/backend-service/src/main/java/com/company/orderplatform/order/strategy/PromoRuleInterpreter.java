package com.company.orderplatform.order.strategy;

import com.company.orderplatform.order.exception.OrderValidationException;
import java.math.BigDecimal;
import java.util.List;

/**
 * Interpreter for a constrained promotional expression language.
 *
 * <p>Supported grammar: {@code VIP}, {@code SUBTOTAL_GE number}, {@code AND}, and {@code OR}.</p>
 */
public final class PromoRuleInterpreter {

    /**
     * Evaluates an expression using customer and subtotal context.
     *
     * @param expression promotional expression
     * @param customerTier customer tier
     * @param subtotal order subtotal
     * @return whether the promotion matches
     */
    public boolean evaluate(
            final String expression,
            final String customerTier,
            final BigDecimal subtotal) {
        if (expression == null || expression.isBlank()) {
            return true;
        }
        final List<String> tokens = List.of(expression.trim().split("\\s+"));
        final boolean first = term(tokens, 0, customerTier, subtotal);
        int index = skipTerm(tokens, 0);
        boolean result = first;
        while (index < tokens.size()) {
            final String operator = tokens.get(index++);
            final boolean next = term(tokens, index, customerTier, subtotal);
            result = switch (operator) {
                case "AND" -> result && next;
                case "OR" -> result || next;
                default -> throw new OrderValidationException("Unsupported promotion operator: " + operator);
            };
            index = skipTerm(tokens, index);
        }
        return result;
    }

    private boolean term(
            final List<String> tokens,
            final int index,
            final String tier,
            final BigDecimal subtotal) {
        if (index >= tokens.size()) {
            throw new OrderValidationException("Incomplete promotion expression");
        }
        return switch (tokens.get(index)) {
            case "VIP" -> "VIP".equalsIgnoreCase(tier);
            case "SUBTOTAL_GE" -> {
                if (index + 1 >= tokens.size()) {
                    throw new OrderValidationException("SUBTOTAL_GE requires an amount");
                }
                try {
                    yield subtotal.compareTo(new BigDecimal(tokens.get(index + 1))) >= 0;
                } catch (NumberFormatException exception) {
                    throw new OrderValidationException("Invalid promotion amount");
                }
            }
            default -> throw new OrderValidationException("Unsupported promotion term: " + tokens.get(index));
        };
    }

    private int skipTerm(final List<String> tokens, final int index) {
        return index + ("SUBTOTAL_GE".equals(tokens.get(index)) ? 2 : 1);
    }
}
