package com.example.outboxcdc.order;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The only item the service writes. Attribute names matter: the Pipe input template reads
 * {@code dynamodb.NewImage.orderId.S} and {@code dynamodb.NewImage.price.N} from the stream record.
 */
@DynamoDbBean
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Order {

    @Getter(onMethod_ = @DynamoDbPartitionKey)
    private String orderId;
    private String bookIsbn;
    private BigDecimal price;
    private OrderStatus status;
    private Instant createdAt;
    private Instant updatedAt;
}
