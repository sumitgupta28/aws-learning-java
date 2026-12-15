package com.example.filterdemo.ticketing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.filterdemo.exception.RequestConflictException;
import com.example.filterdemo.ticketing.dto.SeatStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;

@EnabledIfEnvironmentVariable(named = "REDIS_INTEGRATION_TESTS", matches = "true")
class DistributedTicketingServiceTest {

    @Test
    void sharesStateAndFilterAcrossInstancesAndRecovers() throws Exception {
        final String prefix = "filter-demo:test:" + UUID.randomUUID();
        final Config config = new Config();
        config.useSingleServer().setAddress(System.getenv().getOrDefault(
                "FINTECH_REDIS_ADDRESS", "redis://localhost:6388"));
        final RedissonClient client1 = Redisson.create(config);
        final RedissonClient client2 = Redisson.create(config);
        try {
            final MutableClock clock = new MutableClock();
            final TicketingService first = new TicketingService(clock, client1, prefix);
            final TicketingService second = new TicketingService(clock, client2, prefix);
            first.initialize();
            second.initialize();

            first.hold("A1");
            assertThat(second.seats().getFirst().status()).isEqualTo(SeatStatus.HELD);
            assertThat(client2.<String>getCuckooFilter(prefix + ":holds").exists("A1")).isTrue();
            second.release("A1");
            assertThat(client1.<String>getCuckooFilter(prefix + ":holds").exists("A1")).isFalse();

            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                final var firstAttempt = executor.submit(() -> tryHold(first, "A2"));
                final var secondAttempt = executor.submit(() -> tryHold(second, "A2"));
                assertThat(firstAttempt.get() ^ secondAttempt.get()).isTrue();
            }
            clock.advanceSeconds(30);
            second.expireHolds();
            assertThat(first.seats().get(1).status()).isEqualTo(SeatStatus.AVAILABLE);

            first.hold("B1");
            second.confirm("B1");
            first.hold("B2");
            client1.getCuckooFilter(prefix + ":holds").delete();
            client1.<String, String>getMap(prefix + ":seats").put("__filter_dirty__", "true");
            second.seats();
            assertThat(client2.<String>getCuckooFilter(prefix + ":holds").exists("B2")).isTrue();
            second.initialize();
            assertThat(first.seats().get(10).status()).isEqualTo(SeatStatus.SOLD);
            assertThatThrownBy(() -> second.hold("B1")).isInstanceOf(RequestConflictException.class);

            client1.getMap(prefix + ":seats").delete();
            assertThatThrownBy(first::seats).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("seat state is missing");
            assertThatThrownBy(second::initialize).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("seat state is missing");
        } finally {
            client1.getKeys().deleteByPattern(prefix + ":*");
            client2.shutdown();
            client1.shutdown();
        }
    }

    private boolean tryHold(final TicketingService service, final String seatId) {
        try {
            service.hold(seatId);
            return true;
        } catch (RequestConflictException exception) {
            return false;
        }
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2025-01-01T12:00:00Z");

        void advanceSeconds(final long seconds) {
            now = now.plusSeconds(seconds);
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
            return now;
        }
    }
}
