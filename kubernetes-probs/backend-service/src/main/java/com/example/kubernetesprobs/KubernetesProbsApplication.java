package com.example.kubernetesprobs;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Starts the Kubernetes probes demonstration application.
 */
@SpringBootApplication
public class KubernetesProbsApplication {

    /**
     * Runs the Spring Boot application.
     *
     * @param arguments command-line arguments
     */
    public static void main(final String[] arguments) {
        SpringApplication.run(KubernetesProbsApplication.class, arguments);
    }
}
