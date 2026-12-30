package com.company.orderplatform.order.factory;

import com.company.orderplatform.order.exception.OrderValidationException;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Selects the abstract factory for an order's region.
 */
@Component
public final class RegionalFulfillmentFactorySelector {

    private final List<RegionalFulfillmentFactory> factories;

    /**
     * Creates the selector.
     *
     * @param factories registered regional factories
     */
    public RegionalFulfillmentFactorySelector(final List<RegionalFulfillmentFactory> factories) {
        this.factories = List.copyOf(factories);
    }

    /**
     * Resolves a regional component family.
     *
     * @param region requested region
     * @return created regional components
     */
    public RegionalFulfillmentComponents select(final String region) {
        return factories.stream()
                .filter(factory -> factory.region().equalsIgnoreCase(region))
                .findFirst()
                .orElseThrow(() -> new OrderValidationException("Unsupported order region: " + region))
                .create();
    }
}
