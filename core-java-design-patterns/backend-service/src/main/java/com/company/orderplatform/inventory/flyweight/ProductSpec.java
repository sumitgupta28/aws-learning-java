package com.company.orderplatform.inventory.flyweight;

import java.math.BigDecimal;

/**
 * Immutable product metadata shared among order-line instances.
 *
 * @param productId stable product identifier
 * @param name display name
 * @param unitPrice unit selling price
 * @param weightKg per-unit weight
 * @param currency ISO currency code
 * @param category product category
 */
public record ProductSpec(
        String productId,
        String name,
        BigDecimal unitPrice,
        BigDecimal weightKg,
        String currency,
        String category) {
}
