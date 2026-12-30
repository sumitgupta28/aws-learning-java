package com.company.orderplatform.order.event;

/**
 * Implementor side of the notification bridge.
 */
public interface NotificationChannel {

    /**
     * Delivers a rendered message.
     *
     * @param message rendered message
     */
    void deliver(String message);
}
