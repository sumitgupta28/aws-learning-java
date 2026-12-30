package com.company.orderplatform.order.factory;

/**
 * Matching regional payment, shipping, and tax components.
 *
 * @param region region code
 * @param paymentRoute internal payment route
 * @param shippingMode shipping mode
 * @param taxCalculator region-specific calculator
 */
public record RegionalFulfillmentComponents(
        String region,
        String paymentRoute,
        String shippingMode,
        TaxCalculator taxCalculator) {
}
