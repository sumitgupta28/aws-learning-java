package com.example.registration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;

/** Real Postgres (Flyway) + Floci SQS. The queue is created here because Terraform does not run in tests. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RegistrationFlowIT {

    private static final String QUEUE = "aws-sqs-sns-user-registration-queue";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static GenericContainer<?> floci = new GenericContainer<>("floci/floci:latest").withExposedPorts(4566);

    static String queueUrl;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.aws.endpoint-url", RegistrationFlowIT::flociEndpoint);
    }

    static String flociEndpoint() {
        return "http://" + floci.getHost() + ":" + floci.getMappedPort(4566);
    }

    @BeforeAll
    static void createQueue() {
        try (SqsClient sqs = testSqsClient()) {
            queueUrl = sqs.createQueue(b -> b.queueName(QUEUE)).queueUrl();
        }
    }

    static SqsClient testSqsClient() {
        return SqsClient.builder()
                .endpointOverride(URI.create(flociEndpoint()))
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .build();
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registersUserPersistsRowPublishesEventAndRejectsDuplicate() throws Exception {
        Map<String, String> body = Map.of(
                "fullName", "Grace Hopper", "email", "grace@example.com", "password", "cobol-rules-1959");

        ResponseEntity<JsonNode> created = rest.postForEntity("/api/v1/users/register", body, JsonNode.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String userId = created.getBody().get("userId").asText();
        assertThat(created.getBody().get("status").asText()).isEqualTo("PENDING_VERIFICATION");

        Map<String, Object> row = jdbc.queryForMap("select * from users where id = ?::uuid", userId);
        assertThat(row.get("email")).isEqualTo("grace@example.com");
        assertThat(row.get("status")).isEqualTo("PENDING_VERIFICATION");
        assertThat((String) row.get("password_hash")).startsWith("$2a$").doesNotContain("cobol");

        try (SqsClient sqs = testSqsClient()) {
            List<Message> messages = sqs.receiveMessage(b -> b.queueUrl(queueUrl).waitTimeSeconds(5)).messages();
            assertThat(messages).hasSize(1);
            JsonNode event = objectMapper.readTree(messages.getFirst().body());
            assertThat(event.get("userId").asText()).isEqualTo(userId);
            assertThat(event.get("email").asText()).isEqualTo("grace@example.com");
            assertThat(event.get("fullName").asText()).isEqualTo("Grace Hopper");
            assertThat(event.hasNonNull("eventId")).isTrue();
            assertThat(event.hasNonNull("timestamp")).isTrue();
        }

        ResponseEntity<JsonNode> duplicate = rest.postForEntity("/api/v1/users/register", body, JsonNode.class);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(jdbc.queryForObject("select count(*) from users", Integer.class)).isEqualTo(1);
    }

    @Test
    void healthIncludesDatabase() {
        ResponseEntity<JsonNode> health = rest.getForEntity("/actuator/health", JsonNode.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody().at("/components/db/status").asText()).isEqualTo("UP");
    }
}
