package com.example.outboxcdc.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.outboxcdc.order.Order;
import com.example.outboxcdc.payment.ProcessedEvent;

import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

/** Typed table handles. The tables (and the orders stream) are created by Terraform (see ../terraform). */
@Configuration
public class DynamoTablesConfig {

    @Bean
    DynamoDbTable<Order> orderTable(DynamoDbEnhancedClient client, AppProperties props) {
        return client.table(props.tables().orders(), TableSchema.fromBean(Order.class));
    }

    @Bean
    DynamoDbTable<ProcessedEvent> processedEventTable(DynamoDbEnhancedClient client, AppProperties props) {
        return client.table(props.tables().processedEvents(), TableSchema.fromBean(ProcessedEvent.class));
    }
}
