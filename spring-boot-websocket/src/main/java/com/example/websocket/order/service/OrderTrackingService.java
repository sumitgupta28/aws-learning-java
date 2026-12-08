package com.example.websocket.order.service;

import com.example.websocket.order.domain.DeliveryOrder;
import com.example.websocket.order.domain.OrderStatus;
import com.example.websocket.order.dto.OrderDtos;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderTrackingService {
    private final SimpMessagingTemplate messagingTemplate;
    private final Map<String, DeliveryOrder> orders = new ConcurrentHashMap<>();

    /**
     * Creates and immediately broadcasts a new delivery order.
     * @param customerName customer name
     * @param destination delivery destination
     * @return created order
     */
    public DeliveryOrder create(String customerName, String destination) {
        DeliveryOrder order = new DeliveryOrder(customerName, destination);
        orders.put(order.getId(), order);
        broadcast(order);
        log.info("Created order id={} status={}", order.getId(), order.getStatus());
        return order;
    }

    /**
     * Finds an order by identifier.
     * @param id order identifier
     * @return matching order
     * @throws IllegalArgumentException when the order does not exist
     */
    public DeliveryOrder get(String id) {
        DeliveryOrder order = orders.get(id);
        if (order == null) {
            log.warn("Service: order not found id={}", id);
            throw new IllegalArgumentException("Order not found: " + id);
        }
        log.debug("Service: fetched order id={} status={} progress={}", id, order.getStatus(), order.getProgress());
        return order;
    }

    /**
     * Lists all currently tracked orders.
     * @return immutable snapshot of tracked orders
     */
    public List<DeliveryOrder> findAll() {
        List<DeliveryOrder> result = List.copyOf(orders.values());
        log.debug("Service: returning {} tracked orders", result.size());
        return result;
    }

    /**
     * Changes an order status and broadcasts the resulting state.
     * @param id order identifier
     * @param status new order status
     * @return updated order
     */
    public DeliveryOrder updateStatus(String id, OrderStatus status) {
        DeliveryOrder order = get(id);
        order.setStatus(status);
        if (status == OrderStatus.DELIVERED) {
            order.setProgress(100);
            order.setLatitude(37.7894);
            order.setLongitude(-122.4018);
        }
        if (status == OrderStatus.CANCELLED) {
            order.setProgress(0);
        }
        order.setUpdatedAt(Instant.now());
        broadcast(order);
        log.info("Service: order id={} status changed to {} progress={}", id, order.getStatus(), order.getProgress());
        return order;
    }

    /**
     * Advances active deliveries and broadcasts their latest position every three seconds.
     */
    @Scheduled(fixedDelay = 3000)
    public void simulateDelivery() {
        for (DeliveryOrder order : orders.values()) {
            if (order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.DELIVERED) {
                log.trace("Scheduler: skipping order id={} status={}", order.getId(), order.getStatus());
                continue;
            }

            if (order.getStatus() == OrderStatus.PREPARING && order.getProgress() == 0) {
                order.setStatus(OrderStatus.IN_TRANSIT);
                order.setProgress(8);
            } else {
                order.setStatus(OrderStatus.IN_TRANSIT);
                order.setProgress(Math.min(100, order.getProgress() + 8));
                if (order.getProgress() >= 100) {
                    order.setStatus(OrderStatus.DELIVERED);
                    order.setLatitude(37.7894);
                    order.setLongitude(-122.4018);
                } else {
                    double progress = order.getProgress() / 100.0;
                    order.setLatitude(37.7749 + (37.7894 - 37.7749) * progress);
                    order.setLongitude(-122.4194 + (-122.4018 + 122.4194) * progress);
                }
            }

            order.setUpdatedAt(Instant.now());
            broadcast(order);
            log.debug("Scheduler: moved order id={} status={} progress={} latitude={} longitude={}",
                    order.getId(), order.getStatus(), order.getProgress(), order.getLatitude(), order.getLongitude());
        }
    }

    private void broadcast(DeliveryOrder order) {
        OrderDtos.OrderResponse response = OrderDtos.OrderResponse.from(order);
        messagingTemplate.convertAndSend("/topic/orders/" + order.getId(), response);
        messagingTemplate.convertAndSend("/topic/orders", response);
        log.debug("WebSocket: broadcast order id={} status={} progress={} to order and global topics",
                order.getId(), order.getStatus(), order.getProgress());
    }
}
