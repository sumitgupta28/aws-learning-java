package com.example.outboxcdc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * CDC variant of the transactional outbox. There is no outbox table and no scheduled relay: the DynamoDB Stream of
 * the orders table is the outbox, and an EventBridge Pipe (created by ../terraform) relays INSERTs to SQS.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class OrderServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }
}
