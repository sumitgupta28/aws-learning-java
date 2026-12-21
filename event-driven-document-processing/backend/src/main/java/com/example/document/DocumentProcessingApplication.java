package com.example.document;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Starts the event-driven document processing backend.
 */
@SpringBootApplication
public class DocumentProcessingApplication {

    /**
     * Runs the Spring Boot application.
     *
     * @param args command-line arguments
     */
    public static void main(final String[] args) {
        SpringApplication.run(DocumentProcessingApplication.class, args);
    }
}
