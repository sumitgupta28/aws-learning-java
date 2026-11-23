package com.example.outbox.outbox;

public enum OutboxEventStatus {
    /** Waiting to be sent (first try, or a retry once nextAttemptAt has passed). */
    READY,
    /** Published to SQS. Removed by DynamoDB TTL after app.outbox.sent-ttl. */
    SENT,
    /** Failed app.outbox.max-attempts times; never retried automatically. */
    DEAD
}
