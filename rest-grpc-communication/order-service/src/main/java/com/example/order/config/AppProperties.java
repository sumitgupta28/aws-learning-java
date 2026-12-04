package com.example.order.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app")
public record AppProperties(@DefaultValue Payment payment, @DefaultValue Cors cors) {

    /**
     * @param deadline per-call gRPC deadline; it spans all retry attempts of one call
     */
    public record Payment(@DefaultValue("2s") Duration deadline, @DefaultValue Retry retry) {
    }

    /** gRPC service-config retry policy, applied only to UNAVAILABLE. */
    public record Retry(
            @DefaultValue("3") int maxAttempts,
            @DefaultValue("200ms") Duration initialBackoff,
            @DefaultValue("1s") Duration maxBackoff,
            @DefaultValue("2.0") double backoffMultiplier) {
    }

    public record Cors(@DefaultValue("http://localhost:5177") List<String> allowedOrigins) {
    }
}
