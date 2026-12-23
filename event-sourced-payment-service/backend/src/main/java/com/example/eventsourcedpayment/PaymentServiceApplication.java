package com.example.eventsourcedpayment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

/**
 * Starts the event-sourced payment service.
 */
@SpringBootApplication
@EnableScheduling
public class PaymentServiceApplication {

    /**
     * Starts the Spring Boot application.
     *
     * @param args command-line arguments
     */
    public static void main(String[] args) {
        SpringApplication.run(PaymentServiceApplication.class, args);
    }

    /**
     * Provides the system UTC clock used for payment event timestamps.
     *
     * @return UTC clock
     */
    @Bean
    public Clock paymentClock() {
        return Clock.systemUTC();
    }
}
