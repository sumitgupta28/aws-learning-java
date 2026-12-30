package com.company.orderplatform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Boots the order-pattern reference application.
 */
@SpringBootApplication
public class OrderPlatformApplication {

    /**
     * Starts the Spring application.
     *
     * @param arguments command-line arguments
     */
    public static void main(final String[] arguments) {
        SpringApplication.run(OrderPlatformApplication.class, arguments);
    }
}
