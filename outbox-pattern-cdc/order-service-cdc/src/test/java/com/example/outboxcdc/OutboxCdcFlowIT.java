package com.example.outboxcdc;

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

import com.example.outboxcdc.order.Order;
import com.example.outboxcdc.order.OrderService;
import com.example.outboxcdc.order.OrderStatus;
import com.example.outboxcdc.order.PlaceOrderRequest;
import com.example.outboxcdc.payment.PaymentEvent;
import com.example.outboxcdc.payment.PaymentListener;
import com.example.outboxcdc.payment.ProcessedEvent;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;
import software.amazon.awssdk.services.dynamodb.model.StreamViewType;
import software.amazon.awssdk.services.pipes.PipesClient;
import software.amazon.awssdk.services.pipes.model.DynamoDBStreamStartPosition;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;

/**
 * End-to-end against a throwaway Floci container: service call, DynamoDB Stream, EventBridge Pipe, SQS,
 * listener. Table, stream, queue and pipe are created with the SDK here (mirroring ../terraform) because Terraform
 * is not run in tests. Names are the application.yml defaults.
 */
@SpringBootTest
class OutboxCdcFlowIT {

    static final String ORDERS = "cdc_orders";
    static final String PROCESSED = "cdc_processed_events";
    static final String QUEUE = "cdc-from-order-to-payment-queue";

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
        registry.add("spring.cloud.aws.endpoint", OutboxCdcFlowIT::endpoint);
    }

    @Autowired
    OrderService orderService;
    @Autowired
    PaymentListener paymentListener;
    @Autowired
    DynamoDbTable<Order> orderTable;
    @Autowired
    DynamoDbTable<ProcessedEvent> processedEventTable;

    @Test
    void insertIsRelayedByPipeAndOrderIsPaid() {
        Order order = orderService.placeOrder(new PlaceOrderRequest("978-1", new BigDecimal("19.90")));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(statusOf(order.getOrderId())).isEqualTo(OrderStatus.PAID));

        // The processed marker is keyed by the stream record eventID the Pipe put in the message.
        assertThat(processedFor(order.getOrderId())).isEqualTo(1);
    }

    @Test
    void duplicatePaymentEventIsAppliedOnce() {
        // The Pipe delivers this order's INSERT too, so three deliveries race: the Pipe's message and two direct
        // calls with a fixed eventId (a redelivered message). Whatever wins, the order is paid exactly once.
        Order order = orderService.placeOrder(new PlaceOrderRequest("978-2", new BigDecimal("7.00")));
        PaymentEvent event = new PaymentEvent("dup-evt-1", order.getOrderId(), order.getPrice());

        paymentListener.onPayment(event);
        paymentListener.onPayment(event);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(statusOf(order.getOrderId())).isEqualTo(OrderStatus.PAID);
            assertThat(processedFor(order.getOrderId())).isEqualTo(1);
        });
    }

    private long processedFor(String orderId) {
        return processedEventTable.scan().items().stream().filter(p -> orderId.equals(p.getOrderId())).count();
    }

    private OrderStatus statusOf(String orderId) {
        return orderTable.getItem(Key.builder().partitionValue(orderId).build()).getStatus();
    }

    private static void createResources(String endpoint) {
        var creds = StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"));
        URI uri = URI.create(endpoint);
        try (DynamoDbClient ddb = DynamoDbClient.builder().endpointOverride(uri)
                .region(Region.US_EAST_1).credentialsProvider(creds).build();
                SqsClient sqs = SqsClient.builder().endpointOverride(uri)
                        .region(Region.US_EAST_1).credentialsProvider(creds).build();
                PipesClient pipes = PipesClient.builder().endpointOverride(uri)
                        .region(Region.US_EAST_1).credentialsProvider(creds).build()) {

            String streamArn = ddb.createTable(b -> b.tableName(ORDERS)
                            .billingMode(BillingMode.PAY_PER_REQUEST)
                            .attributeDefinitions(attr("orderId"))
                            .keySchema(hashKey("orderId"))
                            .streamSpecification(s -> s.streamEnabled(true)
                                    .streamViewType(StreamViewType.NEW_AND_OLD_IMAGES)))
                    .tableDescription().latestStreamArn();
            ddb.createTable(b -> b.tableName(PROCESSED).billingMode(BillingMode.PAY_PER_REQUEST)
                    .attributeDefinitions(attr("eventId"))
                    .keySchema(hashKey("eventId")));

            String queueUrl = sqs.createQueue(b -> b.queueName(QUEUE)).queueUrl();
            String queueArn = sqs.getQueueAttributes(b -> b.queueUrl(queueUrl)
                    .attributeNames(QueueAttributeName.QUEUE_ARN)).attributes().get(QueueAttributeName.QUEUE_ARN);

            pipes.createPipe(b -> b.name("cdc-order-inserts-to-sqs")
                    .roleArn("arn:aws:iam::000000000000:role/cdc-order-inserts-to-sqs")
                    .desiredState("RUNNING")
                    .source(streamArn)
                    .sourceParameters(sp -> sp
                            .dynamoDBStreamParameters(d -> d
                                    .startingPosition(DynamoDBStreamStartPosition.TRIM_HORIZON)
                                    .batchSize(1))
                            .filterCriteria(f -> f.filters(fl -> fl.pattern("{\"eventName\":[\"INSERT\"]}"))))
                    .target(queueArn)
                    .targetParameters(tp -> tp.inputTemplate("{\"eventId\": <$.eventID>, "
                            + "\"orderId\": <$.dynamodb.NewImage.orderId.S>, "
                            + "\"amount\": <$.dynamodb.NewImage.price.N>}")));
        }
    }

    private static AttributeDefinition attr(String name) {
        return AttributeDefinition.builder().attributeName(name).attributeType(ScalarAttributeType.S).build();
    }

    private static KeySchemaElement hashKey(String name) {
        return KeySchemaElement.builder().attributeName(name).keyType(KeyType.HASH).build();
    }
}
