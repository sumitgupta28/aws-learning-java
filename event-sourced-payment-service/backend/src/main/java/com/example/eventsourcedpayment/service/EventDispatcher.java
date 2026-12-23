package com.example.eventsourcedpayment.service;

import java.util.UUID;

/**
 * Publishes an event envelope to the configured downstream sink.
 */
public interface EventDispatcher {

    /**
     * Delivers an event using its stable identifier as the sink idempotency key.
     *
     * @param eventId unique event identifier
     * @param eventType stable event type
     * @param payload serialized event payload
     */
    void publish(UUID eventId, String eventType, String payload);
}
