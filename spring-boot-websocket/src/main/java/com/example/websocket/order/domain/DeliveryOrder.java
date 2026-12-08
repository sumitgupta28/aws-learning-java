package com.example.websocket.order.domain;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Mutable in-memory representation of one customer delivery order.
 */
public class DeliveryOrder {
    @Getter
    final private String id;
    @Getter
    final private String customerName;
    @Getter
    final private String destination;
    @Getter @Setter
    private OrderStatus status;
    @Getter @Setter
    private double latitude;
    @Getter @Setter
    private double longitude;
    @Getter @Setter
    private double progress;
    @Getter
    final private String courierName;
    @Getter @Setter
    private Instant updatedAt;

    /**
     * Creates a new order in the preparing state at the initial courier location.
     * @param customerName customer name
     * @param destination delivery destination
     */
    public DeliveryOrder(String customerName, String destination) {
        this.id = UUID.randomUUID().toString();
        this.customerName = customerName;
        this.destination = destination;
        this.status = OrderStatus.PREPARING;
        this.latitude = 37.7749;
        this.longitude = -122.4194;
        this.progress = 0;
        this.courierName = "Alex Morgan";
        this.updatedAt = Instant.now();
    }


}
