package com.example.websocket;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
/**
 * Application entry point for the Spring Boot live order tracking demo.
 */
public class SpringBootWebsocketApplication {
    /**
     * Starts the Spring application and scheduling infrastructure.
     * @param args application arguments
     */
    public static void main(String[] args) {
        SpringApplication.run(SpringBootWebsocketApplication.class, args);
    }
}
