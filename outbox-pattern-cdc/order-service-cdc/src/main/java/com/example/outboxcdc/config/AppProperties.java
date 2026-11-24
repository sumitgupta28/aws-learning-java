package com.example.outboxcdc.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Tables tables, Sqs sqs) {

    public record Tables(String orders, String processedEvents) {
    }

    public record Sqs(String paymentQueue) {
    }
}
