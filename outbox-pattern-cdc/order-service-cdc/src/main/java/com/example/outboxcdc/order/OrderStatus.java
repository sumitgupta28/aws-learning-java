package com.example.outboxcdc.order;

public enum OrderStatus {
    /** Saved; the INSERT is on the DynamoDB Stream but the payment has not been processed yet. */
    PENDING,
    /** The payment listener consumed the event the Pipe forwarded to SQS. */
    PAID
}
