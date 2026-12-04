package com.example.order.service;

import com.example.grpc.payment.v1.PaymentRequest;
import com.example.order.dto.CreateOrderRequest;
import com.example.order.dto.OrderItemDto;
import com.example.order.dto.OrderResponse;
import com.example.order.dto.SimulationMode;
import com.example.order.exceptions.InvalidOrderException;
import com.example.order.exceptions.OrderNotFoundException;
import com.example.order.exceptions.PaymentCallException;
import com.example.order.exceptions.PaymentProcessingException;
import com.example.order.model.Order;
import com.example.order.model.OrderItem;
import com.example.order.model.OrderStatus;
import com.example.order.repository.OrderRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Order lifecycle: persist PENDING, call payment-service over gRPC, record CONFIRMED/FAILED.
 * The gRPC call runs outside any database transaction so a slow payment never holds a connection/lock.
 */
@Slf4j
@Service
public class OrderService {

    private final OrderRepository repository;
    private final PaymentGrpcClient paymentClient;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;
    private final Clock clock;

    public OrderService(OrderRepository repository, PaymentGrpcClient paymentClient,
                        PlatformTransactionManager transactionManager, Clock clock) {
        this.repository = repository;
        this.paymentClient = paymentClient;
        this.tx = new TransactionTemplate(transactionManager);
        this.readOnlyTx = new TransactionTemplate(transactionManager);
        this.readOnlyTx.setReadOnly(true);
        this.clock = clock;
    }

    public OrderResponse placeOrder(CreateOrderRequest request) {
        Order pending = buildPendingOrder(request);
        tx.executeWithoutResult(status -> repository.save(pending));
        UUID orderId = pending.getId();
        log.info("Order {} PENDING for user {} total {} {}", orderId, request.userId(),
                pending.getTotalAmount(), pending.getCurrency());

        PaymentOutcome outcome;
        try {
            outcome = paymentClient.initiatePayment(toPaymentRequest(pending));
        } catch (PaymentCallException e) {
            String reason = describe(e);
            update(orderId, OrderStatus.FAILED, null, reason, e.getAttempts(), e.getLatencyMs());
            throw new PaymentProcessingException(orderId, reason, e.getCode(), e.getAttempts(), e.getLatencyMs());
        }

        if (!outcome.approved()) {
            String reason = outcome.failureReason() != null ? outcome.failureReason() : "Payment " + outcome.status();
            update(orderId, OrderStatus.FAILED, outcome.transactionId(), reason, outcome.attempts(), outcome.latencyMs());
            throw new PaymentProcessingException(orderId, reason, null, outcome.attempts(), outcome.latencyMs());
        }
        return update(orderId, OrderStatus.CONFIRMED, outcome.transactionId(), null,
                outcome.attempts(), outcome.latencyMs());
    }

    public List<OrderResponse> listOrders(String userId) {
        return readOnlyTx.execute(status -> {
            List<Order> orders = userId == null || userId.isBlank()
                    ? repository.findTop50ByOrderByCreatedAtDesc()
                    : repository.findTop50ByUserIdOrderByCreatedAtDesc(userId);
            return orders.stream().map(OrderResponse::from).toList();
        });
    }

    public OrderResponse getOrder(UUID orderId) {
        return readOnlyTx.execute(status -> repository.findById(orderId)
                .map(OrderResponse::from)
                .orElseThrow(() -> new OrderNotFoundException(orderId)));
    }

    private OrderResponse update(UUID orderId, OrderStatus newStatus, String transactionId, String failureReason,
                                 int attempts, long latencyMs) {
        return tx.execute(status -> {
            Order order = repository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
            order.setStatus(newStatus);
            order.setTransactionId(transactionId);
            order.setFailureReason(failureReason);
            order.setPaymentAttempts(attempts);
            order.setPaymentLatencyMs(latencyMs);
            order.setUpdatedAt(clock.instant());
            log.info("Order {} {} txn={} attempts={} latencyMs={}{}", orderId, newStatus, transactionId, attempts,
                    latencyMs, failureReason == null ? "" : " reason=" + failureReason);
            return OrderResponse.from(order);
        });
    }

    private Order buildPendingOrder(CreateOrderRequest request) {
        Instant now = clock.instant();
        Order order = Order.builder()
                .id(UUID.randomUUID())
                .userId(request.userId())
                .status(OrderStatus.PENDING)
                .currency(request.currency())
                .paymentMethodToken(request.paymentMethodToken())
                .simulationMode(request.simulationMode() == null ? SimulationMode.APPROVE : request.simulationMode())
                .createdAt(now)
                .updatedAt(now)
                .build();

        BigDecimal total = BigDecimal.ZERO;
        int line = 1;
        for (OrderItemDto item : request.items()) {
            BigDecimal unitPrice = item.unitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(item.quantity()));
            total = total.add(lineTotal);
            order.addItem(OrderItem.builder()
                    .id(UUID.randomUUID())
                    .lineNumber(line++)
                    .productId(item.productId())
                    .quantity(item.quantity())
                    .unitPrice(unitPrice)
                    .lineTotal(lineTotal)
                    .build());
        }
        // The client sends its own total; the server recomputes it and refuses a mismatch.
        if (total.compareTo(request.totalAmount().setScale(2, RoundingMode.HALF_UP)) != 0) {
            throw new InvalidOrderException("totalAmount " + request.totalAmount()
                    + " does not match the sum of line items " + total);
        }
        order.setTotalAmount(total);
        return order;
    }

    private static PaymentRequest toPaymentRequest(Order order) {
        return PaymentRequest.newBuilder()
                .setOrderId(order.getId().toString())
                .setUserId(order.getUserId())
                .setAmount(order.getTotalAmount().toPlainString())
                .setCurrency(order.getCurrency())
                .setPaymentMethodToken(order.getPaymentMethodToken())
                .setIdempotencyKey(order.getId().toString()) // retries/duplicates never double-charge
                .setSimulationMode(com.example.grpc.payment.v1.SimulationMode.valueOf(order.getSimulationMode().name()))
                .build();
    }

    private static String describe(PaymentCallException e) {
        return switch (e.getCode()) {
            case DEADLINE_EXCEEDED -> "Payment service did not answer within the deadline";
            case UNAVAILABLE -> "Payment service unavailable after " + e.getAttempts() + " attempt(s)";
            case INVALID_ARGUMENT -> "Payment request rejected: " + e.getMessage();
            default -> "Payment call failed: " + e.getMessage();
        };
    }
}
