package com.example.quickbite.order.domain;

import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A food order. The compound index follows the ESR rule: equality on {@code userId} and {@code status},
 * then sort on {@code orderedAt} descending.
 */
@Document(collection = "orders")
@CompoundIndex(name = "user_status_date_idx", def = "{'userId': 1, 'status': 1, 'orderedAt': -1}")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Order {

    public static final String PREPARING = "preparing";
    public static final String DELIVERED = "delivered";

    @Id
    private String id;

    private String userId;

    private String restaurantName;

    private List<String> items;

    private String status;

    private Double total;

    private Instant orderedAt;
}
