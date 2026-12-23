package com.example.eventsourcedpayment.repository;

import com.example.eventsourcedpayment.model.PaymentEvent;

/**
 * Event-store row enriched with persistence ordering metadata.
 *
 * @param globalPosition global event-store position
 * @param aggregateVersion per-payment event position
 * @param event deserialized domain event
 */
public record StoredPaymentEvent(
        long globalPosition,
        long aggregateVersion,
        PaymentEvent event
) {
}
