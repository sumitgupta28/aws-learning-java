package com.example.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.grpc.payment.v1.PaymentStatus;
import com.example.order.dto.CreateOrderRequest;
import com.example.order.dto.OrderItemDto;
import com.example.order.dto.OrderResponse;
import com.example.order.dto.SimulationMode;
import com.example.order.exceptions.InvalidOrderException;
import com.example.order.exceptions.PaymentCallException;
import com.example.order.exceptions.PaymentProcessingException;
import com.example.order.model.OrderStatus;
import com.example.order.repository.OrderRepository;
import io.grpc.Status;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Full order flow against real PostgreSQL (Flyway schema); only the gRPC client is mocked. */
@SpringBootTest
@Testcontainers
class OrderServiceIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    OrderService orderService;
    @Autowired
    OrderRepository repository;
    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    PaymentGrpcClient paymentClient;

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    @Test
    void approvedPaymentConfirmsOrderAndPersistsItems() {
        when(paymentClient.initiatePayment(any()))
                .thenReturn(new PaymentOutcome("txn_abc", PaymentStatus.APPROVED, null, 2, 250));

        OrderResponse order = orderService.placeOrder(request(SimulationMode.APPROVE, "54.07"));

        assertThat(order.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.transactionId()).isEqualTo("txn_abc");
        assertThat(order.paymentAttempts()).isEqualTo(2);
        OrderResponse reloaded = orderService.getOrder(order.orderId());
        assertThat(reloaded.items()).extracting(OrderItemDto::lineTotal)
                .containsExactly(new BigDecimal("39.98"), new BigDecimal("14.09"));
        assertThat(reloaded.totalAmount()).isEqualByComparingTo("54.07");
    }

    @Test
    void declinedPaymentPersistsFailedOrder() {
        when(paymentClient.initiatePayment(any()))
                .thenReturn(new PaymentOutcome("txn_d", PaymentStatus.DECLINED, "Card declined by issuer", 1, 10));

        assertThatThrownBy(() -> orderService.placeOrder(request(SimulationMode.DECLINE, "54.07")))
                .isInstanceOfSatisfying(PaymentProcessingException.class, e -> assertThat(e.declined()).isTrue());

        OrderResponse stored = orderService.listOrders("u-1001").getFirst();
        assertThat(stored.status()).isEqualTo(OrderStatus.FAILED);
        assertThat(stored.failureReason()).isEqualTo("Card declined by issuer");
    }

    @Test
    void grpcFailurePersistsFailedOrderWithAttempts() {
        when(paymentClient.initiatePayment(any()))
                .thenThrow(new PaymentCallException(Status.UNAVAILABLE, 3, 700, null));

        assertThatThrownBy(() -> orderService.placeOrder(request(SimulationMode.SIMULATE_UNAVAILABLE, "54.07")))
                .isInstanceOfSatisfying(PaymentProcessingException.class,
                        e -> assertThat(e.getGrpcCode()).isEqualTo(Status.Code.UNAVAILABLE));

        OrderResponse stored = orderService.listOrders("u-1001").getFirst();
        assertThat(stored.status()).isEqualTo(OrderStatus.FAILED);
        assertThat(stored.paymentAttempts()).isEqualTo(3);
        assertThat(stored.transactionId()).isNull();
    }

    @Test
    void totalMismatchIsRejectedBeforeAnythingIsStored() {
        assertThatThrownBy(() -> orderService.placeOrder(request(SimulationMode.APPROVE, "99.99")))
                .isInstanceOf(InvalidOrderException.class);

        assertThat(repository.count()).isZero();
        verifyNoInteractions(paymentClient);
    }

    @Test
    void databaseRejectsConfirmedOrderWithoutTransaction() {
        when(paymentClient.initiatePayment(any()))
                .thenReturn(new PaymentOutcome("txn_x", PaymentStatus.APPROVED, null, 1, 5));
        OrderResponse order = orderService.placeOrder(request(SimulationMode.APPROVE, "54.07"));

        assertThatThrownBy(() -> jdbc.update("update orders set transaction_id = null where id = ?", order.orderId()))
                .hasMessageContaining("ck_orders_confirmed_has_txn");
    }

    private static CreateOrderRequest request(SimulationMode mode, String total) {
        return new CreateOrderRequest("u-1001",
                List.of(new OrderItemDto("p-1", 2, new BigDecimal("19.99")),
                        new OrderItemDto("p-2", 1, new BigDecimal("14.09"))),
                new BigDecimal(total), "USD", "tok_visa_4242", mode);
    }
}
