package org.learning.orders;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Boots the authenticated order resource server. */
@SpringBootApplication
public class OrderServiceApplication {

  /**
   * Starts the order service.
   *
   * @param arguments command-line arguments
   */
  public static void main(final String[] arguments) {
    SpringApplication.run(OrderServiceApplication.class, arguments);
  }
}
