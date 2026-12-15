package com.example.filterdemo;

import com.example.filterdemo.fintech.config.FintechSeedProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Entry point for the probabilistic data-structure demonstration API. */
@SpringBootApplication
@EnableConfigurationProperties(FintechSeedProperties.class)
@EnableScheduling
public class FilterDemoApplication {

    /**
     * Starts the application.
     *
     * @param args command-line arguments
     */
    public static void main(final String[] args) {
        SpringApplication.run(FilterDemoApplication.class, args);
    }
}
