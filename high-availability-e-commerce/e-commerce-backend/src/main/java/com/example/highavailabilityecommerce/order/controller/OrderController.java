package com.example.highavailabilityecommerce.order.controller;

import com.example.highavailabilityecommerce.order.dto.CreateOrderRequest;
import com.example.highavailabilityecommerce.order.dto.OrderResponse;
import com.example.highavailabilityecommerce.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes order endpoints.
 */
@RestController
@Validated
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;

    /**
     * Creates the order controller.
     *
     * @param orderService order service
     */
    public OrderController(final OrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * Creates an idempotent order.
     *
     * @param idempotencyKey caller retry key
     * @param request order request
     * @return created or existing order
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an order")
    @ApiResponse(responseCode = "201", description = "Order created or replayed")
    @ApiResponse(responseCode = "409", description = "Inventory or idempotency conflict")
    public OrderResponse createOrder(
            @RequestHeader("Idempotency-Key") @NotBlank final String idempotencyKey,
            @Valid @RequestBody final CreateOrderRequest request
    ) {
        return orderService.createOrder(idempotencyKey, request);
    }

    /**
     * Gets an order.
     *
     * @param orderId order identifier
     * @return matching order
     */
    @GetMapping("/{orderId}")
    @Operation(summary = "Get an order")
    @ApiResponse(responseCode = "200", description = "Order returned")
    @ApiResponse(responseCode = "404", description = "Order not found")
    public OrderResponse getOrder(@PathVariable final UUID orderId) {
        return orderService.getOrder(orderId);
    }
}

