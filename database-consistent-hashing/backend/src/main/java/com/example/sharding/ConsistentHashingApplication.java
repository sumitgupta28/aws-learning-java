package com.example.sharding;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point for the consistent hashing demo. */
@SpringBootApplication
public class ConsistentHashingApplication {

    /**
     * Starts the application.
     *
     * @param args command-line arguments
     */
    public static void main(final String[] args) {
        SpringApplication.run(ConsistentHashingApplication.class, args);
    }
}
