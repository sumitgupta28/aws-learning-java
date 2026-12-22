package com.example.highavailabilityecommerce.inventory.service;

import com.example.highavailabilityecommerce.inventory.dto.InventoryResponse;
import java.util.UUID;

/**
 * Stable feature boundary for inventory operations.
 */
public interface InventoryGateway {

    /**
     * Gets stock for a product.
     *
     * @param productId product identifier
     * @return stock state
     */
    InventoryResponse getInventory(UUID productId);

    /**
     * Reserves stock inside the caller transaction.
     *
     * @param productId product identifier
     * @param quantity requested quantity
     * @return updated stock state
     */
    InventoryResponse reserve(UUID productId, int quantity);
}

