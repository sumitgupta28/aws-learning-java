package com.example.outboxcdc.payment;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import com.example.outboxcdc.order.Order;
import com.example.outboxcdc.order.OrderStatus;

import io.awspring.cloud.sqs.annotation.SqsListener;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.model.IgnoreNullsMode;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactUpdateItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * Stand-in for a payment service, fed by the EventBridge Pipe. Idempotent: the processed-event marker and the order
 * update are written in one transaction, and the marker is conditional on the stream eventId not existing yet, so a
 * redelivered message (Pipe retry or SQS redelivery) changes nothing. Returning normally acknowledges (deletes) the
 * SQS message; throwing leaves it for redelivery and, after 3 receives, the DLQ.
 */
@Component
@Slf4j
public class PaymentListener {

    private static final String CONDITIONAL_CHECK_FAILED = "ConditionalCheckFailed";

    private final DynamoDbEnhancedClient enhancedClient;
    private final DynamoDbTable<ProcessedEvent> processedTable;
    private final DynamoDbTable<Order> orderTable;
    private final Clock clock;

    public PaymentListener(DynamoDbEnhancedClient enhancedClient, DynamoDbTable<ProcessedEvent> processedEventTable,
            DynamoDbTable<Order> orderTable, Clock clock) {
        this.enhancedClient = enhancedClient;
        this.processedTable = processedEventTable;
        this.orderTable = orderTable;
        this.clock = clock;
    }

    @SqsListener("${app.sqs.payment-queue}")
    public void onPayment(PaymentEvent event) {
        log.info("Payment event received: eventId={} orderId={} amount={}", event.eventId(), event.orderId(),
                event.amount());
        Instant now = Instant.now(clock);

        Expression firstTime = Expression.builder()
                .expression("attribute_not_exists(eventId)")
                .build();
        Expression orderPending = Expression.builder()
                .expression("#s = :pending")
                .putExpressionName("#s", "status")
                .putExpressionValue(":pending", AttributeValue.fromS(OrderStatus.PENDING.name()))
                .build();
        Order paid = Order.builder().orderId(event.orderId()).status(OrderStatus.PAID).updatedAt(now).build();

        try {
            enhancedClient.transactWriteItems(r -> r
                    .addPutItem(processedTable, TransactPutItemEnhancedRequest.builder(ProcessedEvent.class)
                            .item(new ProcessedEvent(event.eventId(), event.orderId(), now))
                            .conditionExpression(firstTime)
                            .build())
                    .addUpdateItem(orderTable, TransactUpdateItemEnhancedRequest.builder(Order.class)
                            .item(paid)
                            .ignoreNullsMode(IgnoreNullsMode.SCALAR_ONLY) // only touch status and updatedAt
                            .conditionExpression(orderPending)
                            .build()));
            log.info("Order PAID: orderId={} eventId={}", event.orderId(), event.eventId());
        } catch (TransactionCanceledException e) {
            List<CancellationReason> reasons = e.cancellationReasons();
            if (failed(reasons, 0)) {
                log.info("Duplicate payment event ignored: eventId={} orderId={}", event.eventId(), event.orderId());
            } else if (failed(reasons, 1)) {
                // Order missing or not PENDING: retrying will not help, so acknowledge and move on.
                log.warn("Order {} is missing or not PENDING; payment event {} dropped", event.orderId(),
                        event.eventId());
            } else {
                throw e;
            }
        }
    }

    private static boolean failed(List<CancellationReason> reasons, int index) {
        return reasons.size() > index && CONDITIONAL_CHECK_FAILED.equals(reasons.get(index).code());
    }
}
