package com.sumitdev.login;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point for the login service. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class LoginApplication {

    /** Starts the login service.
     *
     * @param args command-line arguments
     */
    public static void main(String[] args) {
        SpringApplication.run(LoginApplication.class, args);
    }
}
