package com.example.outbox.order;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.example.outbox.config.AppProperties;
import com.example.outbox.outbox.OutboxEvent;
import com.example.outbox.outbox.OutboxEventStatus;
import com.example.outbox.outbox.OutboxKeys;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

@Service
@Slf4j
public class OrderService {

    static final String ORDER_CREATED = "OrderCreated";
    private static final int LIST_LIMIT = 100;

    private final DynamoDbEnhancedClient enhancedClient;
    private final DynamoDbTable<Order> orderTable;
    private final DynamoDbTable<OutboxEvent> outboxTable;
    private final ObjectMapper objectMapper;
    private final int shardCount;
    private final Clock clock;

    public OrderService(DynamoDbEnhancedClient enhancedClient, DynamoDbTable<Order> orderTable,
            DynamoDbTable<OutboxEvent> outboxEventTable, ObjectMapper objectMapper, AppProperties props, Clock clock) {
        this.enhancedClient = enhancedClient;
        this.orderTable = orderTable;
        this.outboxTable = outboxEventTable;
        this.objectMapper = objectMapper;
        this.shardCount = props.outbox().shardCount();
        this.clock = clock;
    }

    /**
     * Saves the order and its OrderCreated outbox event in one DynamoDB transaction: either both rows exist or
     * neither does. Nothing is sent to SQS here; the {@link com.example.outbox.outbox.OutboxRelay} does that later.
     */
    public Order placeOrder(PlaceOrderRequest request) {
        Instant now = Instant.now(clock);
        Order order = Order.builder()
                .orderId(UUID.randomUUID().toString())
                .bookIsbn(request.bookIsbn())
                .price(request.price())
                .status(OrderStatus.PENDING)
                .createdAt(now)
                .updatedAt(now)
                .build();

        String eventId = UUID.randomUUID().toString();
        OutboxEvent event = OutboxEvent.builder()
                .eventId(eventId)
                .status(OutboxEventStatus.READY)
                .aggregateType(OutboxEvent.ORDER_AGGREGATE_TYPE)
                .aggregateId(order.getOrderId())
                .eventType(ORDER_CREATED)
                .createdAt(now)
                .nextAttemptAt(now.getEpochSecond())
                .aggregationTypeStatus(OutboxKeys.aggregationTypeStatus(OutboxEvent.ORDER_AGGREGATE_TYPE,
                        OutboxEventStatus.READY, eventId, shardCount))
                .attempts(0)
                .payload(toJson(order))
                .simulateFailure(request.simulateFailure() ? Boolean.TRUE : null)
                .build();

        enhancedClient.transactWriteItems(r -> r
                .addPutItem(orderTable, order)
                .addPutItem(outboxTable, event));

        log.info("Order placed: orderId={} eventId={} shardKey={} simulateFailure={}", order.getOrderId(), eventId,
                event.getAggregationTypeStatus(), request.simulateFailure());
        return order;
    }

    /** Demo view, newest first. A full scan is fine for a demo, not for production. */
    public List<Order> list() {
        return orderTable.scan().items().stream()
                .sorted(Comparator.comparing(Order::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(LIST_LIMIT)
                .toList();
    }

    private String toJson(Order order) {
        try {
            return objectMapper.writeValueAsString(order);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize order " + order.getOrderId(), e);
        }
    }
}
