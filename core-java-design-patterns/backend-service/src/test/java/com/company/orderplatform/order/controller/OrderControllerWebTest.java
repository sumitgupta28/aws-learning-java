package com.company.orderplatform.order.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.orderplatform.order.dto.OrderResponse;
import com.company.orderplatform.order.exception.OrderNotFoundException;
import com.company.orderplatform.order.service.OrderCheckoutFacade;
import com.company.orderplatform.payment.service.PaymentFailedException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrderController.class)
class OrderControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderCheckoutFacade facade;

    @Test
    void returnsCreatedForValidCheckout() throws Exception {
        when(facade.checkout(any())).thenReturn(new OrderResponse(
                "ORD-1",
                "PAID",
                new BigDecimal("10.00"),
                BigDecimal.ZERO,
                new BigDecimal("0.80"),
                new BigDecimal("10.80"),
                "PAY-1",
                List.of(),
                Instant.parse("2026-12-30T10:00:00Z")));

        mockMvc.perform(post("/api/v1/orders")
                        .header("X-Correlation-Id", "web-test-correlation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/orders/ORD-1"))
                .andExpect(header().string("X-Correlation-Id", "web-test-correlation"))
                .andExpect(jsonPath("$.orderId").value("ORD-1"))
                .andExpect(jsonPath("$.state").value("PAID"));
    }

    @Test
    void returnsBadRequestForInvalidRequest() throws Exception {
        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey": "invalid",
                                  "customerReference": "customer",
                                  "region": "US",
                                  "paymentToken": "token-approved",
                                  "lines": []
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("ORDER_VALIDATION_FAILED"));
    }

    @Test
    void returnsNotFoundForUnknownOrder() throws Exception {
        when(facade.findById("missing")).thenThrow(new OrderNotFoundException("missing"));

        mockMvc.perform(get("/api/v1/orders/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ORDER_NOT_FOUND"));
    }

    @Test
    void returnsConflictForPaymentFailure() throws Exception {
        when(facade.checkout(any())).thenThrow(new PaymentFailedException("Payment was declined"));

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("PAYMENT_FAILED"));
    }

    private String validRequest() {
        return """
                {
                  "idempotencyKey": "web-test",
                  "customerReference": "customer",
                  "region": "US",
                  "paymentToken": "token-approved",
                  "customerTier": "STANDARD",
                  "lines": [
                    {"type": "ITEM", "productId": "SKU-BOOK", "quantity": 1}
                  ]
                }
                """;
    }
}
