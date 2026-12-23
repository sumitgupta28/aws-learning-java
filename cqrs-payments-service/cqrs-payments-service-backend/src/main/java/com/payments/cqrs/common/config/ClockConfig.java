package com.payments.cqrs.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Exposes the application clock for deterministic payment timestamps.
 */
@Configuration
public class ClockConfig {

    /**
     * Provides the UTC system clock used by command processing.
     *
     * @return system clock in UTC
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
