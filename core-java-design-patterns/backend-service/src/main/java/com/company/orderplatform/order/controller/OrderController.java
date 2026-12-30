package com.company.orderplatform.order.controller;

import com.company.orderplatform.common.ErrorResponse;
import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import com.company.orderplatform.order.dto.OrderResponse;
import com.company.orderplatform.order.service.OrderCheckoutFacade;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes order checkout and lookup endpoints.
 */
@RestController
@RequestMapping("/api/v1/orders")
public final class OrderController {

    private final OrderCheckoutFacade facade;

    /**
     * Creates the controller.
     *
     * @param facade checkout facade
     */
    public OrderController(final OrderCheckoutFacade facade) {
        this.facade = facade;
    }

    /**
     * Creates or replays an order checkout.
     *
     * @param request validated checkout request
     * @return created response with location
     */
    @Operation(summary = "Create an order checkout")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Order paid"),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid order",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(
                    responseCode = "409",
                    description = "Payment or lifecycle conflict",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping
    public ResponseEntity<OrderResponse> checkout(@Valid @RequestBody final OrderCheckoutRequest request) {
        final OrderResponse response = facade.checkout(request);
        return ResponseEntity.created(URI.create("/api/v1/orders/" + response.orderId())).body(response);
    }

    /**
     * Retrieves an order by ID.
     *
     * @param orderId order identifier
     * @return stored order
     */
    @Operation(summary = "Get an order by ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order found"),
            @ApiResponse(
                    responseCode = "404",
                    description = "Order not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/{orderId}")
    public ResponseEntity<OrderResponse> get(
            @Parameter(description = "Order identifier") @PathVariable("orderId") final String orderId) {
        return ResponseEntity.ok(facade.findById(orderId));
    }
}
