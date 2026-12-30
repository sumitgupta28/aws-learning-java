package com.company.orderplatform.order.event;

import com.company.orderplatform.order.domain.Order;
import org.springframework.stereotype.Component;

/**
 * Bridges paid-order rendering to the selected delivery channel.
 */
@Component
public final class PaidOrderNotification extends OrderNotification {

    /**
     * Creates the paid-order notification bridge.
     *
     * @param channel delivery channel
     */
    public PaidOrderNotification(final NotificationChannel channel) {
        super(channel);
    }

    @Override
    protected String render(final Order order) {
        return "Order " + order.orderId() + " paid with total " + order.total();
    }
}
