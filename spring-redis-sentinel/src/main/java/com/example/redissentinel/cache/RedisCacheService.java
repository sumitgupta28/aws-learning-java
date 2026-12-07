package com.example.redissentinel.cache;

import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class RedisCacheService {
    private final StringRedisTemplate redis;

    public RedisCacheService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void put(String key, String value, Long ttlSeconds) {
        if (ttlSeconds == null) {
            redis.opsForValue().set(key, value);
            return;
        }
        if (ttlSeconds <= 0) {
            throw new IllegalArgumentException("ttlSeconds must be greater than zero");
        }
        redis.opsForValue().set(key, value, Duration.ofSeconds(ttlSeconds));
    }

    public Optional<String> get(String key) {
        return Optional.ofNullable(redis.opsForValue().get(key));
    }

    public boolean delete(String key) {
        return Boolean.TRUE.equals(redis.delete(key));
    }

    public Optional<Duration> ttl(String key) {
        Long seconds = redis.getExpire(key);
        if (seconds == null || seconds < 0) {
            return Optional.empty();
        }
        return Optional.of(Duration.ofSeconds(seconds));
    }
}
