package com.company.orderplatform.payment.adapter;

import com.company.orderplatform.order.domain.Order;
import org.springframework.stereotype.Component;

/**
 * Adapts the order domain model to a semicolon-delimited legacy ERP protocol.
 */
@Component
public final class LegacyErpAdapter implements OrderErpPublisher {

    private final LegacyErpClient client;

    /**
     * Creates the adapter.
     *
     * @param client legacy transport
     */
    public LegacyErpAdapter(final LegacyErpClient client) {
        this.client = client;
    }

    @Override
    public void publish(final Order order) {
        final String payload = String.join(
                ";",
                "ORDER_ID=" + order.orderId(),
                "CUSTOMER=" + order.customerReference(),
                "TOTAL=" + order.total(),
                "STATE=" + order.state());
        client.sendLegacyOrder(payload);
    }
}
