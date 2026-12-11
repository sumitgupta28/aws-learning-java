package com.example.quickbite;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point of the QuickBite food delivery backend. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class QuickBiteApplication {

    /**
     * Starts the application.
     *
     * @param args command line arguments
     */
    public static void main(final String[] args) {
        SpringApplication.run(QuickBiteApplication.class, args);
    }
}
