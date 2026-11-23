package com.example.outbox.payment;

import java.math.BigDecimal;

/**
 * Message published to SQS by the outbox relay.
 *
 * @param eventId outbox event id, used by the consumer to drop duplicates (delivery is at-least-once)
 */
public record PaymentEvent(String eventId, String orderId, BigDecimal amount) {
}
