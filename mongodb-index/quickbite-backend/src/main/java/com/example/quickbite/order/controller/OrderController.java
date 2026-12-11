package com.example.quickbite.order.controller;

import com.example.quickbite.order.dto.OrderResponse;
import com.example.quickbite.order.dto.PlaceOrderRequest;
import com.example.quickbite.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Order endpoints. */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService service;

    /**
     * Places an order.
     *
     * @param request order details
     * @return the created order
     */
    @Operation(summary = "Place an order")
    @ApiResponse(responseCode = "201", description = "Order placed")
    @ApiResponse(responseCode = "404", description = "Unknown user")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse place(@Valid @RequestBody final PlaceOrderRequest request) {
        return service.place(request);
    }

    /**
     * Lists a user's orders, newest first.
     *
     * @param userId the user
     * @param status optional status filter
     * @return matching orders
     */
    @Operation(summary = "List a user's orders", description = "Served by the ESR index user_status_date_idx")
    @ApiResponse(responseCode = "200", description = "Orders")
    @ApiResponse(responseCode = "400", description = "Unknown status")
    @GetMapping
    public List<OrderResponse> list(@RequestParam final String userId,
                                    @RequestParam(required = false) final String status) {
        return service.list(userId, status);
    }
}
