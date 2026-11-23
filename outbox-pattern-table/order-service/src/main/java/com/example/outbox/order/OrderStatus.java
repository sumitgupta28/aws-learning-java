package com.example.outbox.order;

public enum OrderStatus {
    /** Saved together with its OrderCreated outbox event; payment not processed yet. */
    PENDING,
    /** The payment listener consumed the event from SQS. */
    PAID
}
