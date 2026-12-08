package com.example.websocket.order.controller;

import com.example.websocket.order.domain.DeliveryOrder;
import com.example.websocket.order.dto.OrderDtos;
import com.example.websocket.order.service.OrderTrackingService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/orders")
@Tag(name = "Order Tracking", description = "REST APIs for order tracking")
public class OrderController {
    private final OrderTrackingService orders;

    /** Creates a controller backed by the order tracking service. */
    public OrderController(OrderTrackingService orders) {
        this.orders = orders;
    }

    /**
     * Creates a delivery order and starts live tracking for it.
     * @param request order creation details
     * @return the created order with HTTP 201 location
     */
    @Operation(summary = "Create a delivery order")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Order created"),
            @ApiResponse(responseCode = "400", description = "Invalid request")
    })
    @PostMapping
    public ResponseEntity<OrderDtos.OrderResponse> create(@Valid @RequestBody OrderDtos.CreateOrderRequest request) {
        log.debug("REST: creating order for customer={} destination={}", request.customerName(), request.destination());
        DeliveryOrder created = orders.create(request.customerName(), request.destination());
        log.info("REST: created order id={} status={}", created.getId(), created.getStatus());
        return ResponseEntity.created(URI.create("/api/orders/" + created.getId()))
                .body(OrderDtos.OrderResponse.from(created));
    }

    /**
     * Lists all currently tracked orders.
     * @return tracked orders
     */
    @Operation(summary = "List tracked orders")
    @ApiResponse(responseCode = "200", description = "Orders returned")
    @GetMapping
    public List<OrderDtos.OrderResponse> findAll() {
        List<OrderDtos.OrderResponse> result = orders.findAll().stream().map(OrderDtos.OrderResponse::from).toList();
        log.debug("REST: listed {} orders", result.size());
        return result;
    }

    /**
     * Retrieves one tracked order by identifier.
     * @param id order identifier
     * @return current order details
     */
    @Operation(summary = "Get a tracked order")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order found"),
            @ApiResponse(responseCode = "404", description = "Order not found")
    })
    @GetMapping("/{id}")
    public OrderDtos.OrderResponse get(@PathVariable String id) {
        log.debug("REST: fetching order id={}", id);
        OrderDtos.OrderResponse response = OrderDtos.OrderResponse.from(orders.get(id));
        log.debug("REST: fetched order id={} status={} progress={}", id, response.status(), response.progress());
        return response;
    }

    /**
     * Updates an order status and broadcasts the resulting state.
     * @param id order identifier
     * @param request new status
     * @return updated order details
     */
    @Operation(summary = "Update order status")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Status updated"),
            @ApiResponse(responseCode = "400", description = "Invalid status request"),
            @ApiResponse(responseCode = "404", description = "Order not found")
    })
    @PutMapping("/{id}/status")
    public OrderDtos.OrderResponse updateStatus(@PathVariable String id,
                                                 @Valid @RequestBody OrderDtos.UpdateStatusRequest request) {
        if (request.status() == null) {
            log.warn("REST: rejected status update for order id={} because status is missing", id);
            throw new IllegalArgumentException("status is required");
        }
        log.debug("REST: updating order id={} status={}", id, request.status());
        OrderDtos.OrderResponse response = OrderDtos.OrderResponse.from(orders.updateStatus(id, request.status()));
        log.info("REST: updated order id={} status={} progress={}", id, response.status(), response.progress());
        return response;
    }
}
