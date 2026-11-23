package com.example.outbox.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.outbox.order.Order;
import com.example.outbox.outbox.OutboxEvent;
import com.example.outbox.payment.ProcessedEvent;

import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

/** Typed table handles. The tables themselves are created by Terraform (see ../terraform). */
@Configuration
public class DynamoTablesConfig {

    @Bean
    DynamoDbTable<Order> orderTable(DynamoDbEnhancedClient client, AppProperties props) {
        return client.table(props.tables().orders(), TableSchema.fromBean(Order.class));
    }

    @Bean
    DynamoDbTable<OutboxEvent> outboxEventTable(DynamoDbEnhancedClient client, AppProperties props) {
        return client.table(props.tables().outboxEvents(), TableSchema.fromBean(OutboxEvent.class));
    }

    @Bean
    DynamoDbTable<ProcessedEvent> processedEventTable(DynamoDbEnhancedClient client, AppProperties props) {
        return client.table(props.tables().processedEvents(), TableSchema.fromBean(ProcessedEvent.class));
    }
}
