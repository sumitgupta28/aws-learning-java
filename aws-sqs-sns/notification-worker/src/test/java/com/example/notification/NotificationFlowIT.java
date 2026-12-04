package com.example.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;

/**
 * Floci end to end: event on the registration queue -> worker -> SNS topic -> audit queue subscription.
 * Resources mirror messaging.tf because Terraform does not run in tests.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.sqs.wait-time-seconds=1")
class NotificationFlowIT {

    private static final String QUEUE = "aws-sqs-sns-user-registration-queue";

    @Container
    static GenericContainer<?> floci = new GenericContainer<>("floci/floci:latest").withExposedPorts(4566);

    static String queueUrl;
    static String auditQueueUrl;
    static String topicArn;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.aws.endpoint-url", NotificationFlowIT::endpoint);
        registry.add("app.sns.topic-arn", () -> topicArn);
    }

    static String endpoint() {
        return "http://" + floci.getHost() + ":" + floci.getMappedPort(4566);
    }

    static SqsClient sqs() {
        return SqsClient.builder().endpointOverride(URI.create(endpoint())).region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .build();
    }

    static SnsClient sns() {
        return SnsClient.builder().endpointOverride(URI.create(endpoint())).region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .build();
    }

    @BeforeAll
    static void createResources() {
        try (SqsClient sqs = sqs(); SnsClient sns = sns()) {
            String dlqUrl = sqs.createQueue(b -> b.queueName("aws-sqs-sns-user-registration-dlq")).queueUrl();
            String dlqArn = sqs.getQueueAttributes(b -> b.queueUrl(dlqUrl)
                    .attributeNames(QueueAttributeName.QUEUE_ARN)).attributes().get(QueueAttributeName.QUEUE_ARN);
            queueUrl = sqs.createQueue(b -> b.queueName(QUEUE).attributes(Map.of(
                    QueueAttributeName.REDRIVE_POLICY,
                    "{\"deadLetterTargetArn\":\"" + dlqArn + "\",\"maxReceiveCount\":\"3\"}"))).queueUrl();

            auditQueueUrl = sqs.createQueue(b -> b.queueName("aws-sqs-sns-user-welcome-audit-queue")).queueUrl();
            String auditArn = sqs.getQueueAttributes(b -> b.queueUrl(auditQueueUrl)
                    .attributeNames(QueueAttributeName.QUEUE_ARN)).attributes().get(QueueAttributeName.QUEUE_ARN);

            topicArn = sns.createTopic(b -> b.name("aws-sqs-sns-user-welcome-topic")).topicArn();
            sns.subscribe(b -> b.topicArn(topicArn).protocol("sqs").endpoint(auditArn)
                    .attributes(Map.of("RawMessageDelivery", "true")));
        }
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void forwardsRegistrationEventToSnsAndDeletesIt() {
        try (SqsClient sqs = sqs()) {
            sqs.sendMessage(b -> b.queueUrl(queueUrl).messageBody("""
                    {"eventId":"7b0b1c3e-0d5e-4c2a-9f43-2d0f5f0e0b11",
                     "userId":"0f8e2b8a-5a7c-4b0e-8f0e-2c7b9c1d2e3f",
                     "email":"ada@example.com","fullName":"Ada Lovelace",
                     "timestamp":"2026-01-15T10:00:00Z"}"""));

            List<Message> delivered = await().atMost(Duration.ofSeconds(30)).until(
                    () -> sqs.receiveMessage(b -> b.queueUrl(auditQueueUrl).waitTimeSeconds(1)).messages(),
                    messages -> !messages.isEmpty());
            assertThat(delivered.getFirst().body()).contains("Hi Ada Lovelace", "ada@example.com");

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(
                    sqs.getQueueAttributes(b -> b.queueUrl(queueUrl).attributeNames(
                                    QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES,
                                    QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES_NOT_VISIBLE))
                            .attributes().values())
                    .containsOnly("0"));
        }
    }

    @Test
    void healthReportsPollerUp() throws Exception {
        ResponseEntity<String> health = rest.getForEntity("/actuator/health", String.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = objectMapper.readTree(health.getBody());
        assertThat(body.at("/components/sqsPoller/status").asText()).isEqualTo("UP");
    }
}
