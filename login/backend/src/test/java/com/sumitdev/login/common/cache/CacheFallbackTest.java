package com.sumitdev.login.common.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sumitdev.login.common.cache.redis.RedisLoginAttemptCounter;
import com.sumitdev.login.common.cache.redis.RedisSecurityStateCache;
import com.sumitdev.login.common.util.TokenHasher;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CacheFallbackTest {
    private static final Instant START = Instant.parse("2026-03-04T05:06:07Z");

    @Test
    void memoryCacheExpiresUserSecurityStateAndJwks() {
        MutableClock clock = new MutableClock(START);
        MemorySecurityStateCache cache = new MemorySecurityStateCache(properties(), clock);
        UserSecurityState state = new UserSecurityState(
                UUID.randomUUID(), "person@example.com", "hash", "US");

        cache.putUser(state);
        cache.putJwksPayload("{\"keys\":[]}");
        assertThat(cache.findUserByEmail("person@example.com")).contains(state);
        assertThat(cache.findJwksPayload()).contains("{\"keys\":[]}");

        clock.advance(Duration.ofMinutes(6));

        assertThat(cache.findUserByEmail("person@example.com")).isEmpty();
        assertThat(cache.findUserById(state.userId())).isEmpty();
        assertThat(cache.findJwksPayload()).contains("{\"keys\":[]}");
    }

    @Test
    void memoryCounterRemovesAttemptsOutsideSlidingWindow() {
        MutableClock clock = new MutableClock(START);
        MemoryLoginAttemptCounter counter = new MemoryLoginAttemptCounter(
                properties(), new TokenHasher(), clock);

        assertThat(counter.record("person@example.com")).isEqualTo(1);
        clock.advance(Duration.ofMinutes(10));
        assertThat(counter.record("person@example.com")).isEqualTo(2);
        clock.advance(Duration.ofMinutes(6));

        assertThat(counter.record("person@example.com")).isEqualTo(2);
    }

    @Test
    void redisOutageReturnsSafeMissesAndDoesNotThrow() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.opsForValue()).thenThrow(new IllegalStateException("redis unavailable"));
        CacheProperties properties = properties();
        RedisSecurityStateCache cache = new RedisSecurityStateCache(
                redisTemplate, new ObjectMapper(), new TokenHasher(), properties);
        RedisLoginAttemptCounter counter = new RedisLoginAttemptCounter(
                redisTemplate, properties, new TokenHasher(), Clock.fixed(START, ZoneOffset.UTC));

        Optional<UserSecurityState> state = cache.findUserByEmail("person@example.com");
        cache.putUser(new UserSecurityState(UUID.randomUUID(), "person@example.com", "hash", "US"));

        assertThat(state).isEmpty();
        assertThat(cache.findJwksPayload()).isEmpty();
        assertThat(counter.record("person@example.com")).isZero();
    }

    private static CacheProperties properties() {
        return new CacheProperties(CacheProperties.Mode.MEMORY, new CacheProperties.Redis(
                "localhost", 6379, 0, null, null, Duration.ofSeconds(2),
                Duration.ofMinutes(5), Duration.ofHours(1), Duration.ofMinutes(15)));
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
