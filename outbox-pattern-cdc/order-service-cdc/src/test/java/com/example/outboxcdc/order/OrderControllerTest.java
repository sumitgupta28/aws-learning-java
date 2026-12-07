package com.example.outboxcdc.order;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
class OrderControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    OrderService orderService;

    @Test
    void placeOrderReturnsCreated() throws Exception {
        when(orderService.placeOrder(any())).thenReturn(Order.builder().orderId("o-1").bookIsbn("978-0")
                .price(new BigDecimal("9.99")).status(OrderStatus.PENDING).build());

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookIsbn\":\"978-0\",\"price\":9.99}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value("o-1"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void invalidRequestIsBadRequest() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookIsbn\":\"\",\"price\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownOrderIsNotFound() throws Exception {
        when(orderService.get("missing")).thenThrow(new OrderNotFoundException("missing"));

        mvc.perform(get("/api/orders/missing"))
                .andExpect(status().isNotFound());
    }
}
