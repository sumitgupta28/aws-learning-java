package com.company.orderplatform.order.factory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/**
 * Creates the United States fulfillment family.
 */
@Component
public final class UsFulfillmentFactory implements RegionalFulfillmentFactory {

    @Override
    public String region() {
        return "US";
    }

    @Override
    public RegionalFulfillmentComponents create() {
        return new RegionalFulfillmentComponents(
                region(),
                "US_PAYMENT",
                "GROUND",
                amount -> amount.multiply(new BigDecimal("0.08")).setScale(2, RoundingMode.HALF_UP));
    }
}
