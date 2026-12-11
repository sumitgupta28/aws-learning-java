package com.example.quickbite.config;

import com.example.quickbite.order.domain.Order;
import com.example.quickbite.order.repository.OrderRepository;
import com.example.quickbite.restaurant.domain.Restaurant;
import com.example.quickbite.restaurant.repository.RestaurantRepository;
import com.example.quickbite.user.domain.User;
import com.example.quickbite.user.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.stereotype.Component;

/** Seeds sample users, restaurants (around Allen, TX) and orders into empty collections. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final UserRepository users;
    private final RestaurantRepository restaurants;
    private final OrderRepository orders;
    private final Clock clock;

    @Override
    public void run(final String... args) {
        final Instant now = Instant.now(clock);
        if (users.count() == 0) {
            users.saveAll(List.of(
                    User.builder().id("user_123").email("alice@example.com").name("Alice").createdAt(now).build(),
                    User.builder().id("user_456").email("bob@example.com").name("Bob").createdAt(now).build()));
            log.info("Seeded users");
        }
        if (restaurants.count() == 0) {
            restaurants.saveAll(List.of(
                    restaurant("Tonkotsu Allen Ramen", "Japanese", List.of("ramen", "spicy"), 4.7, -96.6700, 33.1030),
                    restaurant("Smokehouse 75 BBQ", "American BBQ", List.of("bbq"), 4.5, -96.6650, 33.1100),
                    restaurant("Green Leaf Kitchen", "Vegetarian", List.of("vegan", "gluten-free"), 4.6, -96.6800,
                            33.1070),
                    restaurant("Taco Loco", "Mexican", List.of("tacos", "spicy"), 4.3, -96.6580, 33.0990),
                    restaurant("Burger Barn", "American", List.of("burgers"), 4.1, -96.6900, 33.1200),
                    restaurant("Spicy Noodle House", "Chinese", List.of("ramen", "spicy"), 4.4, -96.7300, 33.0800),
                    restaurant("Pit Master BBQ Plano", "American BBQ", List.of("bbq", "gluten-free"), 4.8, -96.7000,
                            33.0200),
                    restaurant("Garden Bowl", "Healthy", List.of("vegan", "gluten-free"), 4.2, -96.6200, 33.1500)));
            log.info("Seeded restaurants");
        }
        if (orders.count() == 0) {
            orders.saveAll(List.of(
                    order("user_123", "Tonkotsu Allen Ramen", List.of("Tonkotsu ramen", "Gyoza"), Order.PREPARING,
                            24.50, now.minus(Duration.ofMinutes(12))),
                    order("user_123", "Smokehouse 75 BBQ", List.of("Brisket plate"), Order.DELIVERED, 19.99,
                            now.minus(Duration.ofDays(2))),
                    order("user_123", "Taco Loco", List.of("Al pastor tacos x3"), Order.DELIVERED, 13.25,
                            now.minus(Duration.ofDays(6))),
                    order("user_123", "Green Leaf Kitchen", List.of("Buddha bowl"), Order.DELIVERED, 15.75,
                            now.minus(Duration.ofDays(11))),
                    order("user_456", "Burger Barn", List.of("Double cheeseburger", "Fries"), Order.PREPARING,
                            17.40, now.minus(Duration.ofMinutes(5)))));
            log.info("Seeded orders");
        }
    }

    private Restaurant restaurant(final String name, final String cuisine, final List<String> tags,
                                  final double rating, final double lng, final double lat) {
        return Restaurant.builder().name(name).cuisine(cuisine).tags(tags).rating(rating)
                .location(new GeoJsonPoint(lng, lat)).build();
    }

    private Order order(final String userId, final String restaurant, final List<String> items, final String status,
                        final double total, final Instant at) {
        return Order.builder().userId(userId).restaurantName(restaurant).items(items).status(status).total(total)
                .orderedAt(at).build();
    }
}
