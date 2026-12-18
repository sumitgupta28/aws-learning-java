package com.example.document.phase0;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.S3Event;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3EventNotificationRecord;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Minimal Lambda used to verify Floci S3 notifications, DynamoDB access, and failure routing.
 */
public final class ProbeHandler implements RequestHandler<S3Event, String> {

    private static final String FAIL_PREFIX = "fail/";

    private final DynamoDbClient dynamoDbClient;
    private final String tableName;
    private final Supplier<Instant> clock;

    /**
     * Creates the Lambda handler from runtime environment variables.
     */
    public ProbeHandler() {
        this(createDynamoDbClient(), requireEnvironment("PROBE_TABLE_NAME"), Instant::now);
    }

    ProbeHandler(DynamoDbClient dynamoDbClient, String tableName, Supplier<Instant> clock) {
        this.dynamoDbClient = Objects.requireNonNull(dynamoDbClient);
        this.tableName = Objects.requireNonNull(tableName);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Processes every S3 record and stores a marker before intentionally failing selected records.
     *
     * @param event S3 notification event
     * @param context Lambda invocation context
     * @return summary of the processed records
     */
    @Override
    public String handleRequest(S3Event event, Context context) {
        if (event == null || event.getRecords() == null) {
            throw new IllegalArgumentException("S3 event records are required");
        }

        event.getRecords().forEach(record -> processRecord(record, context));
        return "Processed " + event.getRecords().size() + " record(s)";
    }

    void processRecord(S3EventNotificationRecord record, Context context) {
        String bucket = record.getS3().getBucket().getName();
        String key = record.getS3().getObject().getUrlDecodedKey();
        boolean shouldFail = key.startsWith(FAIL_PREFIX);
        String status = shouldFail ? "FAILED" : "COMPLETED";

        Map<String, AttributeValue> item = new LinkedHashMap<>();
        item.put("bucketAndKey", AttributeValue.fromS(bucket + "#" + key));
        item.put("bucket", AttributeValue.fromS(bucket));
        item.put("objectKey", AttributeValue.fromS(key));
        item.put("eventName", AttributeValue.fromS(record.getEventName()));
        item.put("requestId", AttributeValue.fromS(context.getAwsRequestId()));
        item.put("status", AttributeValue.fromS(status));
        item.put("processedAt", AttributeValue.fromS(clock.get().toString()));

        dynamoDbClient.putItem(builder -> builder.tableName(tableName).item(item));
        context.getLogger().log(String.format(
                "{\"event\":\"lambdaProbeProcessed\",\"bucket\":\"%s\",\"key\":\"%s\",\"status\":\"%s\"}",
                bucket,
                key.replace("\"", "\\\""),
                status));

        if (shouldFail) {
            throw new IllegalStateException("Intentional Phase 0 failure for key " + key);
        }
    }

    private static DynamoDbClient createDynamoDbClient() {
        String endpoint = requireEnvironment("AWS_ENDPOINT_URL");
        DynamoDbClientBuilder builder = DynamoDbClient.builder()
                .region(Region.of(requireEnvironment("AWS_REGION")))
                .credentialsProvider(DefaultCredentialsProvider.create());
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    private static String requireEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required environment variable " + name);
        }
        return value;
    }
}
