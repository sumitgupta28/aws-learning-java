package com.example.outboxcdc.order;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;

@Service
@Slf4j
public class OrderService {

    private static final int LIST_LIMIT = 100;

    private final DynamoDbTable<Order> orderTable;
    private final Clock clock;

    public OrderService(DynamoDbTable<Order> orderTable, Clock clock) {
        this.orderTable = orderTable;
        this.clock = clock;
    }

    /**
     * A single put, no transaction and no outbox row. The write itself produces an INSERT record on the table's
     * DynamoDB Stream, which the EventBridge Pipe turns into a PaymentEvent on SQS. The event cannot be lost or
     * published for an order that was never saved, because it only exists once the write has committed.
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

        orderTable.putItem(PutItemEnhancedRequest.builder(Order.class)
                .item(order)
                .conditionExpression(Expression.builder().expression("attribute_not_exists(orderId)").build())
                .build());

        log.info("Order placed: orderId={} price={} (stream INSERT will be relayed by the Pipe)", order.getOrderId(),
                order.getPrice());
        return order;
    }

    public Order get(String orderId) {
        Order order = orderTable.getItem(Key.builder().partitionValue(orderId).build());
        if (order == null) {
            throw new OrderNotFoundException(orderId);
        }
        return order;
    }

    /** Demo view, newest first. A full scan is fine for a demo, not for production. */
    public List<Order> list() {
        return orderTable.scan().items().stream()
                .sorted(Comparator.comparing(Order::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(LIST_LIMIT)
                .toList();
    }
}
