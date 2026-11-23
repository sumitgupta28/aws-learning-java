package com.example.outbox.outbox;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;

/**
 * One row of the outbox table, written in the same DynamoDB transaction as the business entity.
 * The relay finds work through the GSI {@value #STATUS_INDEX}: partition {@code Order#READY#<shard>}, sort key
 * {@code nextAttemptAt} (epoch seconds).
 */
@DynamoDbBean
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxEvent {

    public static final String STATUS_INDEX = "aggregationTypeStatus-index";
    public static final String ORDER_AGGREGATE_TYPE = "Order";

    @Getter(onMethod_ = @DynamoDbPartitionKey)
    private String eventId;
    private OutboxEventStatus status;
    private String aggregateType;
    private String aggregateId;
    private String eventType;
    private Instant createdAt;
    /** Epoch seconds; the relay only picks the event up once this is in the past. */
    @Getter(onMethod_ = @DynamoDbSecondarySortKey(indexNames = STATUS_INDEX))
    private Long nextAttemptAt;
    /** {@code <aggregateType>#<status>#<shard>}, see {@link OutboxKeys}. */
    @Getter(onMethod_ = @DynamoDbSecondaryPartitionKey(indexNames = STATUS_INDEX))
    private String aggregationTypeStatus;
    private int attempts;
    /** Aggregate serialized as JSON at the time of the change. */
    private String payload;
    /** Epoch seconds; set only once SENT so DynamoDB TTL cleans the row up. */
    private Long ttl;
    /** Last send error, shown in the UI. */
    private String lastError;
    /** Demo only: the relay fails every send of this event. */
    private Boolean simulateFailure;
}
