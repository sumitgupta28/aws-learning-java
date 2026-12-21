package com.example.document.processor;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Performs conditional document lifecycle transitions in DynamoDB.
 */
public class DocumentStateStore {

    private final DynamoDbClient dynamoDbClient;
    private final String tableName;

    /**
     * Creates the state store.
     *
     * @param dynamoDbClient DynamoDB client
     * @param tableName documents table
     */
    public DocumentStateStore(final DynamoDbClient dynamoDbClient, final String tableName) {
        this.dynamoDbClient = Objects.requireNonNull(dynamoDbClient);
        this.tableName = Objects.requireNonNull(tableName);
    }

    /**
     * Claims a pending document for one processing invocation.
     *
     * @param documentId document partition key
     * @param now transition time
     * @return true only when this invocation acquired the document
     */
    public boolean claim(final String documentId, final Instant now) {
        try {
            dynamoDbClient.updateItem(request -> request
                    .tableName(tableName)
                    .key(Map.of("documentId", AttributeValue.fromS(documentId)))
                    .conditionExpression("#status = :pending")
                    .updateExpression("SET #status = :processing, updatedAt = :now REMOVE errorMessage")
                    .expressionAttributeNames(Map.of("#status", "status"))
                    .expressionAttributeValues(Map.of(
                            ":pending", AttributeValue.fromS(DocumentStatus.PENDING.name()),
                            ":processing", AttributeValue.fromS(DocumentStatus.PROCESSING.name()),
                            ":now", AttributeValue.fromS(now.toString()))));
            return true;
        } catch (ConditionalCheckFailedException exception) {
            return false;
        }
    }

    /**
     * Reads the current processing status and error.
     *
     * @param documentId document identifier
     * @return current state, if the record exists
     */
    public Optional<DocumentState> findState(final String documentId) {
        final var response = dynamoDbClient.getItem(request -> request
                .tableName(tableName)
                .key(Map.of("documentId", AttributeValue.fromS(documentId))));
        if (!response.hasItem()) {
            return Optional.empty();
        }
        final Map<String, AttributeValue> item = response.item();
        return Optional.of(new DocumentState(
                DocumentStatus.valueOf(item.get("status").s()),
                item.get("contentType") == null ? null : item.get("contentType").s(),
                item.get("errorMessage") == null ? null : item.get("errorMessage").s()));
    }

    /**
     * Stores successful processing output.
     *
     * @param documentId document identifier
     * @param result generated output
     * @param now completion time
     */
    public void complete(final String documentId, final ProcessingResult result, final Instant now) {
        final Map<String, AttributeValue> expressionValues = new LinkedHashMap<>();
        expressionValues.put(":completed", AttributeValue.fromS(DocumentStatus.COMPLETED.name()));
        expressionValues.put(":processing", AttributeValue.fromS(DocumentStatus.PROCESSING.name()));
        expressionValues.put(":now", AttributeValue.fromS(now.toString()));
        expressionValues.put(":processedKey", AttributeValue.fromS(result.processedKey()));
        expressionValues.put(":metadata", AttributeValue.fromM(toAttributeMap(result.metadata())));

        String update = "SET #status = :completed, processedKey = :processedKey, "
                + "metadata = :metadata, updatedAt = :now";
        if (result.thumbnailKey() != null) {
            expressionValues.put(":thumbnailKey", AttributeValue.fromS(result.thumbnailKey()));
            update += ", thumbnailKey = :thumbnailKey REMOVE errorMessage";
        } else {
            update += " REMOVE errorMessage, thumbnailKey";
        }
        final String expression = update;
        dynamoDbClient.updateItem(request -> request
                .tableName(tableName)
                .key(Map.of("documentId", AttributeValue.fromS(documentId)))
                .conditionExpression("#status = :processing")
                .updateExpression(expression)
                .expressionAttributeNames(Map.of("#status", "status"))
                .expressionAttributeValues(expressionValues));
    }

    /**
     * Stores a terminal failure before Lambda retries and DLQ routing.
     *
     * @param documentId document identifier
     * @param message error description
     * @param now failure time
     */
    public void fail(final String documentId, final String message, final Instant now) {
        final String safeMessage = message == null || message.isBlank()
                ? "Document processing failed"
                : message.substring(0, Math.min(message.length(), 500));
        dynamoDbClient.updateItem(request -> request
                .tableName(tableName)
                .key(Map.of("documentId", AttributeValue.fromS(documentId)))
                .updateExpression("SET #status = :failed, errorMessage = :message, updatedAt = :now")
                .expressionAttributeNames(Map.of("#status", "status"))
                .expressionAttributeValues(Map.of(
                        ":failed", AttributeValue.fromS(DocumentStatus.FAILED.name()),
                        ":message", AttributeValue.fromS(safeMessage),
                        ":now", AttributeValue.fromS(now.toString()))));
    }

    private static Map<String, AttributeValue> toAttributeMap(final Map<String, String> metadata) {
        final Map<String, AttributeValue> attributes = new LinkedHashMap<>();
        metadata.forEach((key, value) -> attributes.put(key, AttributeValue.fromS(value)));
        return attributes;
    }

    /**
     * Current persisted lifecycle state.
     *
     * @param status current status
     * @param contentType persisted MIME type
     * @param errorMessage persisted error
     */
    public record DocumentState(DocumentStatus status, String contentType, String errorMessage) {
    }
}
