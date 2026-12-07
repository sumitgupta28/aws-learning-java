package com.example.redissentinel.cache;

import java.time.Duration;
import java.time.Instant;

public final class CacheDtos {
    private CacheDtos() {
    }

    public record PutRequest(String value, Long ttlSeconds) {
    }

    public record CacheValue(String key, String value, Instant expiresAt) {
        static CacheValue from(String key, String value, Duration ttl) {
            Instant expiresAt = ttl == null || ttl.isNegative()
                    ? null
                    : Instant.now().plus(ttl);
            return new CacheValue(key, value, expiresAt);
        }
    }
}
