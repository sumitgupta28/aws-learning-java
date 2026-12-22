package com.example.highavailabilityecommerce.cart.service;

import com.example.highavailabilityecommerce.cart.dto.AddCartItemRequest;
import com.example.highavailabilityecommerce.cart.dto.CartItem;
import com.example.highavailabilityecommerce.cart.dto.CartResponse;
import com.example.highavailabilityecommerce.common.NotFoundException;
import com.example.highavailabilityecommerce.config.AwsProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;

/**
 * Stores high-churn shopping carts in DynamoDB.
 */
@Service
public class CartService implements CartGateway {

    private static final long CART_TTL_DAYS = 7;

    private final DynamoDbClient dynamoDbClient;
    private final AwsProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /**
     * Creates the cart service.
     *
     * @param dynamoDbClient DynamoDB client
     * @param properties AWS resource configuration
     * @param objectMapper JSON mapper
     * @param clock UTC clock
     */
    public CartService(
            final DynamoDbClient dynamoDbClient,
            final AwsProperties properties,
            final ObjectMapper objectMapper,
            final Clock clock
    ) {
        this.dynamoDbClient = dynamoDbClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /**
     * Creates an empty cart.
     *
     * @return created cart
     */
    public CartResponse createCart() {
        return save(UUID.randomUUID().toString(), List.of());
    }

    /**
     * Retrieves a cart.
     *
     * @param cartId cart identifier
     * @return cart state
     */
    @Override
    public CartResponse getCart(final String cartId) {
        final Map<String, AttributeValue> item = dynamoDbClient.getItem(GetItemRequest.builder()
                .tableName(properties.cartsTable())
                .key(Map.of("cartId", AttributeValue.fromS(cartId)))
                .build()).item();

        if (item.isEmpty()) {
            throw new NotFoundException("Cart not found: " + cartId);
        }
        return toResponse(item);
    }

    /**
     * Adds or replaces a product line.
     *
     * @param cartId cart identifier
     * @param request item change
     * @return updated cart
     */
    public CartResponse addItem(final String cartId, final AddCartItemRequest request) {
        final CartResponse current = getCart(cartId);
        final List<CartItem> items = new ArrayList<>(current.items());
        items.removeIf(item -> item.productId().equals(request.productId()));
        items.add(new CartItem(request.productId(), request.quantity()));
        return save(cartId, items);
    }

    /**
     * Removes a cart line.
     *
     * @param cartId cart identifier
     * @param productId product identifier
     * @return updated cart
     */
    public CartResponse removeItem(final String cartId, final UUID productId) {
        final CartResponse current = getCart(cartId);
        final List<CartItem> items = new ArrayList<>(current.items());
        items.removeIf(item -> item.productId().equals(productId));
        return save(cartId, items);
    }

    /**
     * Deletes a completed cart.
     *
     * @param cartId cart identifier
     */
    @Override
    public void deleteCart(final String cartId) {
        dynamoDbClient.deleteItem(builder -> builder
                .tableName(properties.cartsTable())
                .key(Map.of("cartId", AttributeValue.fromS(cartId))));
    }

    private CartResponse save(final String cartId, final List<CartItem> items) {
        final Instant updatedAt = Instant.now(clock);
        final Instant expiresAt = updatedAt.plusSeconds(CART_TTL_DAYS * 24 * 60 * 60);
        final Map<String, AttributeValue> item = new HashMap<>();
        item.put("cartId", AttributeValue.fromS(cartId));
        item.put("items", AttributeValue.fromS(serialize(items)));
        item.put("updatedAt", AttributeValue.fromS(updatedAt.toString()));
        item.put("expiresAt", AttributeValue.fromN(Long.toString(expiresAt.getEpochSecond())));

        dynamoDbClient.putItem(builder -> builder
                .tableName(properties.cartsTable())
                .item(item));
        return new CartResponse(cartId, List.copyOf(items), updatedAt, expiresAt);
    }

    private CartResponse toResponse(final Map<String, AttributeValue> item) {
        return new CartResponse(
                item.get("cartId").s(),
                deserialize(item.get("items").s()),
                Instant.parse(item.get("updatedAt").s()),
                Instant.ofEpochSecond(Long.parseLong(item.get("expiresAt").n()))
        );
    }

    private String serialize(final List<CartItem> items) {
        try {
            return objectMapper.writeValueAsString(items);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize cart", exception);
        }
    }

    private List<CartItem> deserialize(final String payload) {
        try {
            return objectMapper.readValue(
                    payload,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, CartItem.class)
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not deserialize cart", exception);
        }
    }
}

