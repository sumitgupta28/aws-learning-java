package com.example.quickbite.order.repository;

import com.example.quickbite.order.domain.Order;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

/** Repository for {@link Order}; both finders are served by {@code user_status_date_idx}. */
@Repository
public interface OrderRepository extends MongoRepository<Order, String> {

    /**
     * Finds a user's orders in a given status, newest first.
     *
     * @param userId the user
     * @param status the status
     * @return matching orders
     */
    List<Order> findByUserIdAndStatusOrderByOrderedAtDesc(String userId, String status);

    /**
     * Finds all of a user's orders, newest first.
     *
     * @param userId the user
     * @return matching orders
     */
    List<Order> findByUserIdOrderByOrderedAtDesc(String userId);
}
