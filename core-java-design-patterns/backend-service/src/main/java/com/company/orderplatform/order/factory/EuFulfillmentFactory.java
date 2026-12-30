package com.company.orderplatform.order.factory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/**
 * Creates the European Union fulfillment family.
 */
@Component
public final class EuFulfillmentFactory implements RegionalFulfillmentFactory {

    @Override
    public String region() {
        return "EU";
    }

    @Override
    public RegionalFulfillmentComponents create() {
        return new RegionalFulfillmentComponents(
                region(),
                "EU_PAYMENT",
                "PARCEL",
                amount -> amount.multiply(new BigDecimal("0.20")).setScale(2, RoundingMode.HALF_UP));
    }
}
