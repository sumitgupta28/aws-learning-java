package com.example.payment.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app")
public record AppProperties(@DefaultValue Simulation simulation) {

    /**
     * @param timeoutDelay how long SIMULATE_TIMEOUT sleeps; must exceed order-service's client deadline (2s)
     */
    public record Simulation(@DefaultValue("4s") Duration timeoutDelay) {
    }
}
