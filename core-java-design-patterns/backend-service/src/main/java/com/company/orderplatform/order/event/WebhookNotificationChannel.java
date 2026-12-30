package com.company.orderplatform.order.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Deterministic webhook channel used by the notification bridge.
 */
@Slf4j
@Component
public final class WebhookNotificationChannel implements NotificationChannel {

    @Override
    public void deliver(final String message) {
        log.info("Webhook notification delivered payloadLength={}", message.length());
    }
}
