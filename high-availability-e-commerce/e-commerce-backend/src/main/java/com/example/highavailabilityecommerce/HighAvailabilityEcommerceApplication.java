package com.example.highavailabilityecommerce;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Starts the high-availability order API.
 */
@SpringBootApplication
public class HighAvailabilityEcommerceApplication {

    /**
     * Runs the Spring Boot application.
     *
     * @param arguments application arguments
     */
    public static void main(final String[] arguments) {
        SpringApplication.run(HighAvailabilityEcommerceApplication.class, arguments);
    }
}

