package com.sumitdev.login.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Provides a replaceable clock for time-sensitive behavior. */
@Configuration
public class ClockConfig {

    /**
     * Creates the UTC system clock.
     *
     * @return the application clock
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
