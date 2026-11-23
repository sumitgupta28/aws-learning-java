package com.example.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import com.example.outbox.order.Order;
import com.example.outbox.order.OrderService;
import com.example.outbox.order.OrderStatus;
import com.example.outbox.order.PlaceOrderRequest;
import com.example.outbox.outbox.OutboxEvent;
import com.example.outbox.outbox.OutboxEventStatus;
import com.example.outbox.payment.PaymentEvent;
import com.example.outbox.payment.PaymentListener;
import com.example.outbox.payment.ProcessedEvent;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.GlobalSecondaryIndex;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.Projection;
import software.amazon.awssdk.services.dynamodb.model.ProjectionType;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;
import software.amazon.awssdk.services.sqs.SqsClient;

/**
 * End-to-end against a throwaway Floci container. Tables and the queue are created with the SDK here
 * (mirroring ../terraform) because Terraform is not run in tests.
 */
@SpringBootTest
class OutboxFlowIT {

    static final GenericContainer<?> FLOCI = new GenericContainer<>("floci/floci:latest")
            .withExposedPorts(4566)
            .waitingFor(Wait.forListeningPort());

    static {
        FLOCI.start();
        createResources(endpoint());
    }

    static String endpoint() {
        return "http://" + FLOCI.getHost() + ":" + FLOCI.getMappedPort(4566);
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.aws.endpoint", OutboxFlowIT::endpoint);
        registry.add("app.outbox.poll-interval", () -> "500ms");
        registry.add("app.outbox.retry-delay", () -> "1s");
    }

    @Autowired
    OrderService orderService;
    @Autowired
    PaymentListener paymentListener;
    @Autowired
    DynamoDbTable<Order> orderTable;
    @Autowired
    DynamoDbTable<OutboxEvent> outboxEventTable;
    @Autowired
    DynamoDbTable<ProcessedEvent> processedEventTable;

    @Test
    void orderIsPublishedThroughOutboxAndPaid() {
        Order order = orderService.placeOrder(new PlaceOrderRequest("978-1", new BigDecimal("19.90"), false));

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            OutboxEvent event = eventFor(order.getOrderId());
            assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.SENT);
            assertThat(event.getTtl()).isNotNull();
            assertThat(orderTable.getItem(Key.builder().partitionValue(order.getOrderId()).build()).getStatus())
                    .isEqualTo(OrderStatus.PAID);
        });
    }

    @Test
    void failingEventIsRetriedThenDead() {
        Order order = orderService.placeOrder(new PlaceOrderRequest("978-2", new BigDecimal("5.00"), true));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            OutboxEvent event = eventFor(order.getOrderId());
            assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.DEAD);
            assertThat(event.getAttempts()).isEqualTo(3);
            assertThat(event.getAggregationTypeStatus()).isEqualTo("Order#DEAD#0");
        });
        assertThat(orderTable.getItem(Key.builder().partitionValue(order.getOrderId()).build()).getStatus())
                .isEqualTo(OrderStatus.PENDING);
    }

    @Test
    void duplicatePaymentEventIsAppliedOnce() {
        // simulateFailure keeps the relay from publishing, so only the two direct calls below reach the listener.
        Order order = orderService.placeOrder(new PlaceOrderRequest("978-3", new BigDecimal("7.00"), true));
        PaymentEvent event = new PaymentEvent("dup-evt-1", order.getOrderId(), order.getPrice());

        paymentListener.onPayment(event);
        paymentListener.onPayment(event);

        assertThat(orderTable.getItem(Key.builder().partitionValue(order.getOrderId()).build()).getStatus())
                .isEqualTo(OrderStatus.PAID);
        assertThat(processedEventTable.scan().items().stream()
                .filter(p -> p.getEventId().equals("dup-evt-1"))).hasSize(1);
    }

    private OutboxEvent eventFor(String orderId) {
        return outboxEventTable.scan().items().stream()
                .filter(e -> orderId.equals(e.getAggregateId()))
                .findFirst()
                .orElseThrow();
    }

    private static void createResources(String endpoint) {
        var creds = StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"));
        try (DynamoDbClient ddb = DynamoDbClient.builder().endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1).credentialsProvider(creds).build();
                SqsClient sqs = SqsClient.builder().endpointOverride(URI.create(endpoint))
                        .region(Region.US_EAST_1).credentialsProvider(creds).build()) {
            simpleTable(ddb, "orders", "orderId");
            simpleTable(ddb, "processed_events", "eventId");
            ddb.createTable(b -> b.tableName("outbox_events")
                    .billingMode(BillingMode.PAY_PER_REQUEST)
                    .attributeDefinitions(
                            attr("eventId", ScalarAttributeType.S),
                            attr("aggregationTypeStatus", ScalarAttributeType.S),
                            attr("nextAttemptAt", ScalarAttributeType.N))
                    .keySchema(key("eventId", KeyType.HASH))
                    .globalSecondaryIndexes(GlobalSecondaryIndex.builder()
                            .indexName(OutboxEvent.STATUS_INDEX)
                            .keySchema(key("aggregationTypeStatus", KeyType.HASH), key("nextAttemptAt", KeyType.RANGE))
                            .projection(Projection.builder().projectionType(ProjectionType.ALL).build())
                            .build()));
            sqs.createQueue(b -> b.queueName("from-order-to-payment-queue"));
        }
    }

    private static void simpleTable(DynamoDbClient ddb, String name, String hashKey) {
        ddb.createTable(b -> b.tableName(name).billingMode(BillingMode.PAY_PER_REQUEST)
                .attributeDefinitions(attr(hashKey, ScalarAttributeType.S))
                .keySchema(key(hashKey, KeyType.HASH)));
    }

    private static AttributeDefinition attr(String name, ScalarAttributeType type) {
        return AttributeDefinition.builder().attributeName(name).attributeType(type).build();
    }

    private static KeySchemaElement key(String name, KeyType type) {
        return KeySchemaElement.builder().attributeName(name).keyType(type).build();
    }
}
