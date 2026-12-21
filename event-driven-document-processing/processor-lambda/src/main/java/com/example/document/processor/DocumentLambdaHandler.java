package com.example.document.processor;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.S3Event;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3EventNotificationRecord;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/**
 * Handles S3 object-created notifications and updates document processing state.
 */
public class DocumentLambdaHandler implements RequestHandler<S3Event, String> {

    private final DocumentProcessor processor;
    private final DocumentStateStore stateStore;
    private final String ingestBucket;
    private final Clock clock;

    /**
     * Creates the handler from Lambda environment variables.
     */
    public DocumentLambdaHandler() {
        this(createS3Client(), createDynamoDbClient(),
                requireEnvironment("DOCUMENT_INGEST_BUCKET"),
                requireEnvironment("DOCUMENT_PROCESSED_BUCKET"),
                requireEnvironment("DOCUMENT_TABLE_NAME"),
                Clock.systemUTC());
    }

    DocumentLambdaHandler(
            final S3Client s3Client,
            final DynamoDbClient dynamoDbClient,
            final String ingestBucket,
            final String processedBucket,
            final String documentsTable,
            final Clock clock) {
        this.processor = new DocumentProcessor(s3Client, processedBucket, clock);
        this.stateStore = new DocumentStateStore(dynamoDbClient, documentsTable);
        this.ingestBucket = ingestBucket;
        this.clock = clock;
    }

    DocumentLambdaHandler(
            final DocumentProcessor processor,
            final DocumentStateStore stateStore,
            final String ingestBucket,
            final Clock clock) {
        this.processor = Objects.requireNonNull(processor);
        this.stateStore = Objects.requireNonNull(stateStore);
        this.ingestBucket = Objects.requireNonNull(ingestBucket);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Processes all records in an S3 event.
     *
     * @param event S3 event
     * @param context Lambda invocation context
     * @return processing summary
     */
    @Override
    public String handleRequest(final S3Event event, final Context context) {
        if (event == null || event.getRecords() == null || event.getRecords().isEmpty()) {
            throw new IllegalArgumentException("At least one S3 event record is required");
        }
        event.getRecords().forEach(record -> processRecord(record, context));
        return "Processed " + event.getRecords().size() + " record(s)";
    }

    void processRecord(final S3EventNotificationRecord record, final Context context) {
        final String bucket = record.getS3().getBucket().getName();
        final String key = record.getS3().getObject().getUrlDecodedKey();
        final String documentId = documentIdFromKey(key);
        final long startedAt = System.nanoTime();
        if (!ingestBucket.equals(bucket)) {
            throw new IllegalArgumentException("Unexpected ingest bucket " + bucket);
        }

        final var current = stateStore.findState(documentId)
                .orElseThrow(() -> new IllegalStateException("Document record is missing for " + documentId));
        if (current.status() == DocumentStatus.COMPLETED) {
            log(context, "alreadyCompleted", bucket, key, documentId, startedAt, "COMPLETED");
            return;
        }
        if (current.status() == DocumentStatus.FAILED) {
            throw new IllegalStateException("Previous processing failure for " + documentId + ": "
                    + current.errorMessage());
        }
        if (!stateStore.claim(documentId, now())) {
            log(context, "claimSkipped", bucket, key, documentId, startedAt, current.status().name());
            return;
        }

        try {
            final String contentType = current.contentType() == null || current.contentType().isBlank()
                    ? contentTypeFromKey(key)
                    : current.contentType();
            final ProcessingResult result = processor.process(bucket, key, documentId, contentType);
            stateStore.complete(documentId, result, now());
            log(context, "documentProcessed", bucket, key, documentId, startedAt, "COMPLETED");
        } catch (Exception exception) {
            stateStore.fail(documentId, exception.getMessage(), now());
            log(context, "documentFailed", bucket, key, documentId, startedAt, "FAILED");
            throw new IllegalStateException("Failed to process document " + documentId, exception);
        }
    }

    private Instant now() {
        return clock.instant();
    }

    private static String documentIdFromKey(final String key) {
        final String prefix = "uploads/";
        if (key == null || !key.startsWith(prefix)) {
            throw new IllegalArgumentException("Object key must begin with uploads/");
        }
        final int separator = key.indexOf('/', prefix.length());
        if (separator < 0) {
            throw new IllegalArgumentException("Object key must contain a document identifier");
        }
        final String documentId = key.substring(prefix.length(), separator);
        if (documentId.isBlank()) {
            throw new IllegalArgumentException("Document identifier cannot be blank");
        }
        return documentId;
    }

    private static String contentTypeFromKey(final String key) {
        final String lower = key.toLowerCase();
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".pdf")) {
            return "application/pdf";
        }
        throw new IllegalArgumentException("Unsupported file extension in " + key);
    }

    private static void log(
            final Context context,
            final String event,
            final String bucket,
            final String key,
            final String documentId,
            final long startedAt,
            final String status) {
        final long processingTimeMs = Math.max(0, (System.nanoTime() - startedAt) / 1_000_000);
        context.getLogger().log(String.format(
                "{\"event\":\"%s\",\"requestId\":\"%s\",\"documentId\":\"%s\",\"bucket\":\"%s\","
                        + "\"key\":\"%s\",\"processingTimeMs\":%d,\"status\":\"%s\"}",
                event, context.getAwsRequestId(), documentId, bucket,
                key.replace("\\", "\\\\").replace("\"", "\\\""),
                processingTimeMs, status));
    }

    private static S3Client createS3Client() {
        final var builder = S3Client.builder()
                .region(Region.of(requireEnvironment("AWS_REGION")))
                .credentialsProvider(DefaultCredentialsProvider.create());
        final String endpoint = environment("AWS_ENDPOINT_URL");
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
        }
        return builder.build();
    }

    private static DynamoDbClient createDynamoDbClient() {
        final var builder = DynamoDbClient.builder()
                .region(Region.of(requireEnvironment("AWS_REGION")))
                .credentialsProvider(DefaultCredentialsProvider.create());
        final String endpoint = environment("AWS_ENDPOINT_URL");
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    private static String requireEnvironment(final String name) {
        final String value = environment(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required environment variable " + name);
        }
        return value;
    }

    private static String environment(final String name) {
        return System.getenv(name);
    }
}
