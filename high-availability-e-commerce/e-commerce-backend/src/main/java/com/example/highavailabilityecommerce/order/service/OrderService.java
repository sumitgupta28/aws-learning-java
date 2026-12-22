package com.example.highavailabilityecommerce.order.service;

import com.example.highavailabilityecommerce.cart.dto.CartResponse;
import com.example.highavailabilityecommerce.cart.service.CartGateway;
import com.example.highavailabilityecommerce.common.ConflictException;
import com.example.highavailabilityecommerce.common.NotFoundException;
import com.example.highavailabilityecommerce.order.domain.Order;
import com.example.highavailabilityecommerce.order.domain.OrderItem;
import com.example.highavailabilityecommerce.order.domain.OrderStatus;
import com.example.highavailabilityecommerce.order.dto.CreateOrderRequest;
import com.example.highavailabilityecommerce.order.dto.OrderItemResponse;
import com.example.highavailabilityecommerce.order.dto.OrderResponse;
import com.example.highavailabilityecommerce.order.repository.OrderRepository;
import com.example.highavailabilityecommerce.inventory.service.InventoryGateway;
import com.example.highavailabilityecommerce.product.service.ProductCatalog;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * Coordinates idempotent cart-to-order conversion.
 */
@Service
@Transactional(readOnly = true)
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductCatalog productCatalog;
    private final InventoryGateway inventoryGateway;
    private final CartGateway cartGateway;
    private final IdempotencyService idempotencyService;
    private final Clock clock;

    /**
     * Creates the order service.
     *
     * @param orderRepository order repository
     * @param productCatalog product feature boundary
     * @param inventoryGateway inventory feature boundary
     * @param cartGateway cart feature boundary
     * @param idempotencyService idempotency service
     * @param clock UTC clock
     */
    public OrderService(
            final OrderRepository orderRepository,
            final ProductCatalog productCatalog,
            final InventoryGateway inventoryGateway,
            final CartGateway cartGateway,
            final IdempotencyService idempotencyService,
            final Clock clock
    ) {
        this.orderRepository = orderRepository;
        this.productCatalog = productCatalog;
        this.inventoryGateway = inventoryGateway;
        this.cartGateway = cartGateway;
        this.idempotencyService = idempotencyService;
        this.clock = clock;
    }

    /**
     * Creates an order from a cart while enforcing idempotency.
     *
     * @param idempotencyKey caller-provided retry key
     * @param request cart selection
     * @return created or previously completed order
     */
    @Transactional
    public OrderResponse createOrder(final String idempotencyKey, final CreateOrderRequest request) {
        final String requestHash = hash(request.cartId());
        final var existingClaim = idempotencyService.claim(idempotencyKey, requestHash);

        if (existingClaim.isPresent()) {
            return resolveExistingOrder(idempotencyKey, existingClaim.orElseThrow());
        }

        try {
            final OrderResponse response = createNewOrder(idempotencyKey, request.cartId());
            idempotencyService.complete(idempotencyKey, response.id().toString());
            return response;
        } catch (RuntimeException exception) {
            idempotencyService.release(idempotencyKey);
            throw exception;
        }
    }

    /**
     * Gets an order.
     *
     * @param orderId order identifier
     * @return matching order
     */
    public OrderResponse getOrder(final UUID orderId) {
        return orderRepository.findById(orderId)
                .map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("Order not found: " + orderId));
    }

    private OrderResponse createNewOrder(final String idempotencyKey, final String cartId) {
        final CartResponse cart = cartGateway.getCart(cartId);
        if (cart.items().isEmpty()) {
            throw new ConflictException("Cannot order an empty cart");
        }

        final Instant now = Instant.now(clock);
        final Order order = Order.builder()
                .id(UUID.randomUUID())
                .idempotencyKey(idempotencyKey)
                .cartId(cartId)
                .status(OrderStatus.CONFIRMED)
                .totalAmount(java.math.BigDecimal.ZERO)
                .createdAt(now)
                .updatedAt(now)
                .build();

        for (final var cartItem : cart.items()) {
            final var product = productCatalog.getProduct(cartItem.productId());
            inventoryGateway.reserve(product.id(), cartItem.quantity());
            order.addItem(OrderItem.builder()
                    .id(UUID.randomUUID())
                    .productId(product.id())
                    .sku(product.sku())
                    .productName(product.name())
                    .quantity(cartItem.quantity())
                    .unitPrice(product.unitPrice())
                    .lineTotal(product.unitPrice().multiply(java.math.BigDecimal.valueOf(cartItem.quantity())))
                    .build());
        }

        final Order saved = orderRepository.saveAndFlush(order);
        cartGateway.deleteCart(cartId);
        return toResponse(saved);
    }

    private OrderResponse resolveExistingOrder(
            final String idempotencyKey,
            final Map<String, AttributeValue> claim
    ) {
        if ("COMPLETED".equals(claim.get("status").s())) {
            return getOrder(UUID.fromString(claim.get("orderId").s()));
        }
        final String pendingOrderId = claim.getOrDefault("orderId", AttributeValue.fromS("")).s();
        if (!pendingOrderId.isBlank()) {
            return getOrder(UUID.fromString(pendingOrderId));
        }
        return orderRepository.findByIdempotencyKey(idempotencyKey)
                .map(this::toResponse)
                .orElseThrow(() -> new ConflictException("Order request is already in progress"));
    }

    private OrderResponse toResponse(final Order order) {
        final List<OrderItemResponse> items = order.getItems().stream()
                .map(item -> new OrderItemResponse(
                        item.getProductId(),
                        item.getSku(),
                        item.getProductName(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getLineTotal()
                ))
                .toList();
        return new OrderResponse(
                order.getId(),
                order.getCartId(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getCreatedAt(),
                items
        );
    }

    private String hash(final String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))
            );
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}

