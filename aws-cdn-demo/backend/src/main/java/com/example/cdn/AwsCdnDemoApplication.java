package com.example.cdn;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point for the local S3 presigned-upload CDN demo.
 */
@SpringBootApplication
public class AwsCdnDemoApplication {
    /**
     * Starts the Spring Boot application.
     * @param args application arguments
     */
    public static void main(String[] args) {
        SpringApplication.run(AwsCdnDemoApplication.class, args);
    }
}
