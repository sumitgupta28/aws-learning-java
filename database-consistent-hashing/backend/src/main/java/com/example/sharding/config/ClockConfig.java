package com.example.sharding.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Provides an injectable clock. */
@Configuration
public class ClockConfig {

    /**
     * Creates the UTC system clock.
     *
     * @return UTC clock
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
