package com.example.quickbite.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/**
 * Order returned by the API.
 *
 * @param id             order id
 * @param userId         user id
 * @param restaurantName restaurant name
 * @param items          items
 * @param status         {@code preparing} or {@code delivered}
 * @param total          total
 * @param orderedAt      order time
 */
@Schema(description = "An order")
public record OrderResponse(String id, String userId, String restaurantName, List<String> items,
                            String status, Double total, Instant orderedAt) {
}
