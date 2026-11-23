package com.example.outbox.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Tables tables, Sqs sqs, Outbox outbox) {

    public record Tables(String orders, String outboxEvents, String processedEvents) {
    }

    public record Sqs(String paymentQueue) {
    }

    /**
     * @param pollInterval delay between two relay runs (read directly by {@code @Scheduled})
     * @param maxAttempts  failed sends before an event becomes DEAD
     * @param retryDelay   how long a failed event waits before the relay picks it up again
     * @param shardCount   number of GSI partitions READY events are spread over
     * @param sentTtl      how long SENT events stay in the table before DynamoDB TTL removes them
     * @param pageSize     GSI query page size
     */
    public record Outbox(Duration pollInterval, int maxAttempts, Duration retryDelay, int shardCount, Duration sentTtl,
            int pageSize) {
    }
}
