package com.company.orderplatform.order.factory;

/**
 * Abstract factory for a matching family of regional fulfillment components.
 */
public interface RegionalFulfillmentFactory {

    /**
     * Reports which region this factory creates.
     *
     * @return supported region
     */
    String region();

    /**
     * Creates the regional component family.
     *
     * @return regional components
     */
    RegionalFulfillmentComponents create();
}
