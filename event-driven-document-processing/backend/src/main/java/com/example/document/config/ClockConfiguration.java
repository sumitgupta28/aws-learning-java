package com.example.document.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Provides a replaceable clock for deterministic timestamps.
 */
@Configuration
public class ClockConfiguration {

    /**
     * Creates the system UTC clock.
     *
     * @return application clock
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
