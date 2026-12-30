package org.learning.orders.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Provides the service clock. */
@Configuration
public class ClockConfig {

  /**
   * Uses the system UTC clock.
   *
   * @return system UTC clock
   */
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
