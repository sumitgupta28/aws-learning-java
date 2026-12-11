package com.example.quickbite.order.service;

import com.example.quickbite.exception.NotFoundException;
import com.example.quickbite.order.domain.Order;
import com.example.quickbite.order.dto.OrderResponse;
import com.example.quickbite.order.dto.PlaceOrderRequest;
import com.example.quickbite.order.repository.OrderRepository;
import com.example.quickbite.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Order placement and history. */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final Set<String> STATUSES = Set.of(Order.PREPARING, Order.DELIVERED);

    private final OrderRepository repository;
    private final UserRepository userRepository;
    private final Clock clock;

    /**
     * Places a new order in the {@code preparing} status.
     *
     * @param request order details
     * @return the saved order
     * @throws NotFoundException when the user does not exist
     */
    public OrderResponse place(final PlaceOrderRequest request) {
        if (!userRepository.existsById(request.userId())) {
            throw new NotFoundException("No user with id '" + request.userId() + "'");
        }
        final Order saved = repository.save(Order.builder()
                .userId(request.userId())
                .restaurantName(request.restaurantName())
                .items(request.items())
                .status(Order.PREPARING)
                .total(request.total())
                .orderedAt(Instant.now(clock))
                .build());
        log.info("Order {} placed by user {} at {}", saved.getId(), saved.getUserId(), saved.getRestaurantName());
        return toResponse(saved);
    }

    /**
     * Lists a user's orders newest first, optionally restricted to a status.
     *
     * @param userId the user
     * @param status {@code preparing}, {@code delivered}, or null/blank for all
     * @return matching orders
     * @throws IllegalArgumentException when the status is unknown
     */
    public List<OrderResponse> list(final String userId, final String status) {
        final List<Order> orders;
        if (status == null || status.isBlank()) {
            orders = repository.findByUserIdOrderByOrderedAtDesc(userId);
        } else if (STATUSES.contains(status)) {
            orders = repository.findByUserIdAndStatusOrderByOrderedAtDesc(userId, status);
        } else {
            throw new IllegalArgumentException("status must be 'preparing' or 'delivered'");
        }
        log.info("Listed {} orders for user {} (status={})", orders.size(), userId, status);
        return orders.stream().map(this::toResponse).toList();
    }

    private OrderResponse toResponse(final Order o) {
        return new OrderResponse(o.getId(), o.getUserId(), o.getRestaurantName(), o.getItems(), o.getStatus(),
                o.getTotal(), o.getOrderedAt());
    }
}
