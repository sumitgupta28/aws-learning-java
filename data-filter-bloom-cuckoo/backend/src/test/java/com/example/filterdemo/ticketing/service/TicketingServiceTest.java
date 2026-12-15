package com.example.filterdemo.ticketing.service;

import com.example.filterdemo.exception.RequestConflictException;
import com.example.filterdemo.ticketing.dto.SeatResponse;
import com.example.filterdemo.ticketing.dto.SeatStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RCuckooFilter;
import org.redisson.api.RLock;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketingServiceTest {

    private MutableClock clock;
    private TicketingService service;
    @Mock private RedissonClient redisson;
    @Mock private RCuckooFilter<String> filter;
    @Mock private RMap<String, String> seats;
    @Mock private RLock lock;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2025-01-01T12:00:00Z"));
        final Map<String, String> saved = new ConcurrentHashMap<>();
        when(redisson.<String>getCuckooFilter("test:holds")).thenReturn(filter);
        when(redisson.<String, String>getMap("test:seats")).thenReturn(seats);
        when(redisson.getLock("test:lock")).thenReturn(lock);
        lenient().when(filter.add(anyString())).thenReturn(true);
        lenient().when(seats.readAllMap()).thenAnswer(invocation -> Map.copyOf(saved));
        lenient().when(seats.containsKey(anyString())).thenAnswer(invocation -> saved.containsKey(invocation.getArgument(0)));
        lenient().when(seats.get(anyString())).thenAnswer(invocation -> saved.get(invocation.getArgument(0)));
        lenient().when(seats.put(anyString(), anyString())).thenAnswer(invocation ->
                saved.put(invocation.getArgument(0), invocation.getArgument(1)));
        lenient().when(seats.putIfAbsent(anyString(), anyString())).thenAnswer(invocation ->
                saved.putIfAbsent(invocation.getArgument(0), invocation.getArgument(1)));
        lenient().when(seats.remove(anyString())).thenAnswer(invocation -> saved.remove(invocation.getArgument(0)));
        lenient().when(seats.remove(anyString(), anyString())).thenAnswer(invocation ->
                saved.remove(invocation.getArgument(0), invocation.getArgument(1)));
        lenient().when(seats.replace(anyString(), anyString(), anyString())).thenAnswer(invocation ->
                saved.replace(invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2)));
        service = new TicketingService(clock, redisson, "test");
        service.initialize();
    }

    @Test
    void redisStateExposesSeatEntriesAndKeyNames() {
        service.hold("A3");

        final var views = service.redisState();

        assertThat(views).extracting(com.example.filterdemo.common.RedisKeyView::key)
                .containsExactly("test:holds", "test:seats");
        assertThat(views.get(1).entries()).containsKeys("A3", "__metadata__");
    }

    @Test
    void holdExpiresAfterThirtySeconds() {
        SeatResponse held = service.hold("A7");
        clock.advanceSeconds(30);
        service.expireHolds();

        assertThat(held.countdownSeconds()).isEqualTo(30);
        assertThat(service.seats().get(6).status()).isEqualTo(SeatStatus.AVAILABLE);
    }

    @Test
    void heldSeatCanBeReleased() {
        service.hold("B3");

        SeatResponse released = service.release("b3");

        assertThat(released.seatId()).isEqualTo("B3");
        assertThat(released.status()).isEqualTo(SeatStatus.AVAILABLE);
    }

    @Test
    void confirmationPersistsAndCannotBeHeldAgain() {
        service.hold("B10");
        SeatResponse sold = service.confirm("B10");
        clock.advanceSeconds(60);
        service.expireHolds();

        assertThat(sold.status()).isEqualTo(SeatStatus.SOLD);
        assertThat(sold.countdownSeconds()).isZero();
        assertThat(service.seats()).last().extracting(SeatResponse::status).isEqualTo(SeatStatus.SOLD);
        assertThatThrownBy(() -> service.hold("B10")).isInstanceOf(RequestConflictException.class);
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(final Instant instant) {
            this.instant = instant;
        }

        private void advanceSeconds(final long seconds) {
            instant = instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(final ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
