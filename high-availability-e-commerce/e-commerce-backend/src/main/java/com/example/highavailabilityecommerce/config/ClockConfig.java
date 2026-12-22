package com.example.highavailabilityecommerce.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides a replaceable clock for time-dependent behavior.
 */
@Configuration
public class ClockConfig {

    /**
     * Creates the UTC system clock.
     *
     * @return system clock
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}

