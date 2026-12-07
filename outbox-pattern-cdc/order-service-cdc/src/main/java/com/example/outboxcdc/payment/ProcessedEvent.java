package com.example.outboxcdc.payment;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;

import java.time.Instant;

/** Marks an event id as already applied by the payment listener (consumer-side idempotency). */
@DynamoDbBean
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProcessedEvent {

    @Getter(onMethod_ = @DynamoDbPartitionKey)
    private String eventId;
    private String orderId;
    private Instant processedAt;
}
