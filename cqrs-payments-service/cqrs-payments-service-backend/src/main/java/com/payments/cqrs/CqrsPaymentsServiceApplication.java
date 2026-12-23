package com.payments.cqrs;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Starts the CQRS payment service.
 */
@SpringBootApplication
@EnableScheduling
public class CqrsPaymentsServiceApplication {

    private CqrsPaymentsServiceApplication() {
    }

    /**
     * Runs the payment service.
     *
     * @param arguments command-line arguments
     */
    public static void main(String[] arguments) {
        SpringApplication.run(CqrsPaymentsServiceApplication.class, arguments);
    }
}
