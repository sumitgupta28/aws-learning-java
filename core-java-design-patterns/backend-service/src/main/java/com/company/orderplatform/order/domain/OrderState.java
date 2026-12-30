package com.company.orderplatform.order.domain;

import com.company.orderplatform.order.exception.InvalidOrderStateException;
import java.util.Set;

/**
 * Order lifecycle state with explicit transition rules.
 */
public enum OrderState {
    PENDING(Set.of("PAID", "CANCELLED")),
    PAID(Set.of("SHIPPED", "CANCELLED")),
    SHIPPED(Set.of()),
    CANCELLED(Set.of());

    private final Set<String> targets;

    OrderState(final Set<String> targets) {
        this.targets = targets;
    }

    /**
     * Validates and performs a state transition.
     *
     * @param target requested state
     * @return target state
     */
    public OrderState transitionTo(final OrderState target) {
        if (!targets.contains(target.name())) {
            throw new InvalidOrderStateException("Cannot transition order from " + this + " to " + target);
        }
        return target;
    }
}
