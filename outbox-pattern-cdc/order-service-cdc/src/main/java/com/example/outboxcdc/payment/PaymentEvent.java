package com.example.outboxcdc.payment;

import java.math.BigDecimal;

/**
 * Message the EventBridge Pipe puts on SQS. Its shape comes from the Pipe's input template, not from Java code:
 * {@code {"eventId": <$.eventID>, "orderId": <$.dynamodb.NewImage.orderId.S>, "amount": <$.dynamodb.NewImage.price.N>}}.
 *
 * @param eventId DynamoDB stream record id; unique per item change and identical on Pipe retries, so the consumer
 *                uses it to drop duplicates (delivery is at-least-once)
 */
public record PaymentEvent(String eventId, String orderId, BigDecimal amount) {
}
