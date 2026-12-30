package com.company.orderplatform.inventory.service;

import com.company.orderplatform.inventory.flyweight.ProductSpec;
import java.util.Optional;

/**
 * Resolves canonical product metadata.
 */
public interface CatalogService {

    /**
     * Looks up a product.
     *
     * @param productId product identifier
     * @return matching product or empty
     */
    Optional<ProductSpec> findById(String productId);
}
