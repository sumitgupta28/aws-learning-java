package com.example.order.repository;

import com.example.order.model.Order;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    List<Order> findTop50ByUserIdOrderByCreatedAtDesc(String userId);

    List<Order> findTop50ByOrderByCreatedAtDesc();
}
