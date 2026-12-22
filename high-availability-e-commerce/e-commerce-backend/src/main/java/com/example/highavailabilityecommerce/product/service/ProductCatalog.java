package com.example.highavailabilityecommerce.product.service;

import com.example.highavailabilityecommerce.product.dto.ProductResponse;
import java.util.UUID;

/**
 * Stable feature boundary for product catalog reads.
 */
public interface ProductCatalog {

    /**
     * Gets product and availability details.
     *
     * @param productId product identifier
     * @return product details
     */
    ProductResponse getProduct(UUID productId);
}

