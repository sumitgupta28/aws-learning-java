package com.company.orderplatform.order.event;

import com.company.orderplatform.order.domain.Order;

/**
 * Notification abstraction decoupled from delivery channels.
 */
public abstract class OrderNotification {

    private final NotificationChannel channel;

    /**
     * Creates a bridged notification.
     *
     * @param channel delivery implementation
     */
    protected OrderNotification(final NotificationChannel channel) {
        this.channel = channel;
    }

    /**
     * Renders and sends an order notification.
     *
     * @param order paid order
     */
    public final void send(final Order order) {
        channel.deliver(render(order));
    }

    /**
     * Renders a notification independently of its channel.
     *
     * @param order order aggregate
     * @return rendered message
     */
    protected abstract String render(Order order);
}
