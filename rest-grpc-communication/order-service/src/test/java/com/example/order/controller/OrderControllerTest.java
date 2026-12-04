package com.example.order.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.order.config.AppProperties;
import com.example.order.dto.OrderItemDto;
import com.example.order.dto.OrderResponse;
import com.example.order.dto.SimulationMode;
import com.example.order.exceptions.OrderNotFoundException;
import com.example.order.exceptions.PaymentProcessingException;
import com.example.order.model.Order;
import com.example.order.model.OrderStatus;
import com.example.order.service.OrderService;
import io.grpc.Status;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrderController.class)
@EnableConfigurationProperties(AppProperties.class)
class OrderControllerTest {

    private static final UUID ORDER_ID = UUID.fromString("7d0f3c1e-0000-4000-8000-000000000001");
    private static final String VALID = """
            {"userId":"u-1001","items":[{"productId":"p-1","quantity":2,"unitPrice":19.99}],
             "totalAmount":39.98,"currency":"USD","paymentMethodToken":"tok_visa_4242","simulationMode":"%s"}
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    OrderService orderService;

    @Test
    void approvedOrderReturns201() throws Exception {
        when(orderService.placeOrder(any())).thenReturn(order(OrderStatus.CONFIRMED));

        mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content(VALID.formatted("APPROVE")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/orders/" + ORDER_ID))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.transactionId").value("txn_1"))
                .andExpect(jsonPath("$.items[0].lineTotal").value(39.98));
    }

    @Test
    void invalidPayloadReturnsValidationProblem() throws Exception {
        String invalid = """
                {"userId":"","items":[{"productId":"p-1","quantity":0,"unitPrice":19.99}],
                 "totalAmount":39.98,"currency":"usd","paymentMethodToken":"tok"}
                """;

        mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("userId")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("currency")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("items[0].quantity")));
    }

    @Test
    void unknownSimulationModeIsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content(VALID.formatted("EXPLODE")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void declinedPaymentReturns402() throws Exception {
        when(orderService.placeOrder(any())).thenThrow(
                new PaymentProcessingException(ORDER_ID, "Card declined by issuer", null, 1, 12));

        mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content(VALID.formatted("DECLINE")))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.type").value("https://example.com/problems/payment-declined"))
                .andExpect(jsonPath("$.detail").value("Card declined by issuer"))
                .andExpect(jsonPath("$.orderId").value(ORDER_ID.toString()))
                .andExpect(jsonPath("$.orderStatus").value("FAILED"));
    }

    @Test
    void unavailableAfterRetriesReturns503() throws Exception {
        when(orderService.placeOrder(any())).thenThrow(new PaymentProcessingException(ORDER_ID,
                "Payment service unavailable after 3 attempt(s)", Status.Code.UNAVAILABLE, 3, 640));

        mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID.formatted("SIMULATE_UNAVAILABLE")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.grpcStatus").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.attempts").value(3))
                .andExpect(jsonPath("$.latencyMs").value(640));
    }

    @Test
    void deadlineExceededReturns504() throws Exception {
        when(orderService.placeOrder(any())).thenThrow(new PaymentProcessingException(ORDER_ID,
                "Payment service did not answer within the deadline", Status.Code.DEADLINE_EXCEEDED, 1, 2003));

        mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID.formatted("SIMULATE_TIMEOUT")))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.grpcStatus").value("DEADLINE_EXCEEDED"));
    }

    @Test
    void unknownOrderReturns404() throws Exception {
        when(orderService.getOrder(ORDER_ID)).thenThrow(new OrderNotFoundException(ORDER_ID));

        mvc.perform(get("/api/v1/orders/" + ORDER_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Order not found"));
    }

    private static OrderResponse order(OrderStatus status) {
        Instant now = Instant.parse("2026-12-04T10:00:00Z");
        return new OrderResponse(ORDER_ID, "u-1001", status, new BigDecimal("39.98"), "USD", "tok_visa_4242",
                SimulationMode.APPROVE, "txn_1", null, 1, 15L,
                List.of(new OrderItemDto("p-1", 2, new BigDecimal("19.99"), new BigDecimal("39.98"))),
                now, now);
    }
}
