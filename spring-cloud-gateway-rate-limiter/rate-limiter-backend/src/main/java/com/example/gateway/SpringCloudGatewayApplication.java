package com.example.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Application entry point for the reactive API gateway. */
@SpringBootApplication
public class SpringCloudGatewayApplication {
    /** Starts the Spring Cloud Gateway application. */
    public static void main(String[] args) {
        SpringApplication.run(SpringCloudGatewayApplication.class, args);
    }
}
