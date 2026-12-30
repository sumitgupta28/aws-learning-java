package com.company.orderplatform.inventory.flyweight;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Component;

/**
 * Singleton flyweight factory that interns immutable product metadata.
 */
@Component
public final class ProductSpecFlyweightFactory {

    private final ConcurrentMap<String, ProductSpec> specifications = new ConcurrentHashMap<>();

    /**
     * Returns the canonical specification for a product.
     *
     * @param product candidate product specification
     * @return shared canonical instance
     */
    public ProductSpec intern(final ProductSpec product) {
        return specifications.computeIfAbsent(product.productId(), ignored -> product);
    }
}
