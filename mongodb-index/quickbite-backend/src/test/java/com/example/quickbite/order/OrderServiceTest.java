package com.example.quickbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.quickbite.exception.NotFoundException;
import com.example.quickbite.order.dto.PlaceOrderRequest;
import com.example.quickbite.order.repository.OrderRepository;
import com.example.quickbite.order.service.OrderService;
import com.example.quickbite.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderServiceTest {

    private final OrderRepository repository = mock(OrderRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final OrderService service = new OrderService(repository, users,
            Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));

    @Test
    void placedOrderStartsPreparing() {
        when(users.existsById("u1")).thenReturn(true);
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        final var response = service.place(new PlaceOrderRequest("u1", "R", List.of("x"), 10.0));
        assertThat(response.status()).isEqualTo("preparing");
    }

    @Test
    void unknownUserIsRejected() {
        assertThatThrownBy(() -> service.place(new PlaceOrderRequest("nope", "R", List.of("x"), 10.0)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void statusFilterUsesEsrFinder() {
        when(repository.findByUserIdAndStatusOrderByOrderedAtDesc("u1", "delivered")).thenReturn(List.of());
        service.list("u1", "delivered");
        verify(repository).findByUserIdAndStatusOrderByOrderedAtDesc("u1", "delivered");
    }

    @Test
    void unknownStatusIsRejected() {
        assertThatThrownBy(() -> service.list("u1", "bogus")).isInstanceOf(IllegalArgumentException.class);
    }
}
