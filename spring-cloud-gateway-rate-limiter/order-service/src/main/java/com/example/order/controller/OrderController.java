package com.example.order.controller;

import com.example.order.dto.OrderDtos;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** REST endpoints for the downstream order demo. */
@RestController
@RequestMapping("/api/orders")
@Slf4j
public class OrderController {

    /** Lists the static demo orders. */
    @GetMapping
    public List<OrderDtos.OrderResponse> findAll() {
        List<OrderDtos.OrderResponse> orders = OrderDtos.initialOrders();
        log.info("OrderService: listing {} demo orders", orders.size());
        return orders;
    }

    /** Creates an in-memory demo order response. */
    @PostMapping
    public ResponseEntity<OrderDtos.OrderResponse> create(@Valid @RequestBody OrderDtos.CreateOrderRequest request) {
        log.info("OrderService: creating order customer={} item={}", request.customerName(), request.item());
        OrderDtos.OrderResponse created = new OrderDtos.OrderResponse(
                "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                request.customerName(), request.item(), "CREATED");
        log.info("OrderService: created order id={} status={}", created.id(), created.status());
        return ResponseEntity.created(URI.create("/api/orders/" + created.id())).body(created);
    }
}
