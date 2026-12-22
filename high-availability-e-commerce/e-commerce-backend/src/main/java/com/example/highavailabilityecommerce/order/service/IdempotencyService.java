package com.example.highavailabilityecommerce.order.service;

import com.example.highavailabilityecommerce.common.ConflictException;
import com.example.highavailabilityecommerce.config.AwsProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;

/**
 * Claims order idempotency keys in DynamoDB.
 */
@Service
public class IdempotencyService {

    private static final long IDEMPOTENCY_TTL_HOURS = 24;

    private final DynamoDbClient dynamoDbClient;
    private final AwsProperties properties;
    private final Clock clock;

    /**
     * Creates the idempotency service.
     *
     * @param dynamoDbClient DynamoDB client
     * @param properties AWS resource configuration
     * @param clock UTC clock
     */
    public IdempotencyService(
            final DynamoDbClient dynamoDbClient,
            final AwsProperties properties,
            final Clock clock
    ) {
        this.dynamoDbClient = dynamoDbClient;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Claims a key or returns the existing claim.
     *
     * @param key idempotency key
     * @param requestHash stable request hash
     * @return existing record if the key was already claimed
     */
    public Optional<Map<String, AttributeValue>> claim(final String key, final String requestHash) {
        final Instant now = Instant.now(clock);
        try {
            dynamoDbClient.putItem(builder -> builder
                    .tableName(properties.idempotencyTable())
                    .conditionExpression("attribute_not_exists(idempotencyKey)")
                    .item(Map.of(
                            "idempotencyKey", AttributeValue.fromS(key),
                            "requestHash", AttributeValue.fromS(requestHash),
                            "status", AttributeValue.fromS("PENDING"),
                            "expiresAt", AttributeValue.fromN(Long.toString(
                                    now.plusSeconds(IDEMPOTENCY_TTL_HOURS * 60 * 60).getEpochSecond()))
                    )));
            return Optional.empty();
        } catch (ConditionalCheckFailedException exception) {
            final Map<String, AttributeValue> item = dynamoDbClient.getItem(builder -> builder
                    .tableName(properties.idempotencyTable())
                    .key(Map.of("idempotencyKey", AttributeValue.fromS(key)))
                    .build()).item();
            if (!requestHash.equals(item.get("requestHash").s())) {
                throw new ConflictException("Idempotency key was already used with different request data");
            }
            return Optional.of(item);
        }
    }

    /**
     * Marks a claim as completed.
     *
     * @param key idempotency key
     * @param orderId created order identifier
     */
    public void complete(final String key, final String orderId) {
        dynamoDbClient.updateItem(builder -> builder
                .tableName(properties.idempotencyTable())
                .key(Map.of("idempotencyKey", AttributeValue.fromS(key)))
                .updateExpression("SET #status = :status, orderId = :orderId")
                .expressionAttributeNames(Map.of("#status", "status"))
                .expressionAttributeValues(Map.of(
                        ":status", AttributeValue.fromS("COMPLETED"),
                        ":orderId", AttributeValue.fromS(orderId)
                ))
                .conditionExpression("attribute_exists(idempotencyKey)")
                .returnValues(ReturnValue.NONE));
    }

    /**
     * Releases a failed or partially completed claim.
     *
     * @param key idempotency key
     */
    public void release(final String key) {
        dynamoDbClient.deleteItem(builder -> builder
                .tableName(properties.idempotencyTable())
                .key(Map.of("idempotencyKey", AttributeValue.fromS(key))));
    }
}

