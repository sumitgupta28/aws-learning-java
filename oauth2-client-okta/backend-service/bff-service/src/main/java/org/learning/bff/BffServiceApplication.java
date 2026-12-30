package org.learning.bff;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Starts the browser-facing Backend-for-Frontend service. */
@SpringBootApplication
public class BffServiceApplication {

  /**
   * Starts the BFF application.
   *
   * @param arguments command-line arguments
   */
  public static void main(final String[] arguments) {
    SpringApplication.run(BffServiceApplication.class, arguments);
  }
}
