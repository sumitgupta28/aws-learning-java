package com.example.redissentinel.cache.dto;

import java.time.Duration;
import java.time.Instant;

public final class CacheDtos {
    private CacheDtos() {
    }

    public enum RedisValueType {
        STRING, HASH, LIST, SET, ZSET, STREAM
    }

    public record PutRequest(
            RedisValueType type, // Optional: defaults to STRING if omitted
            Object value,
            Long ttlSeconds
    ) {
    }

    public record CacheValue(
            String key,
            RedisValueType type,
            Object value,
            long ttlSeconds,
            Instant expiresAt
    ) {
        public static CacheValue from(String key, RedisValueType type, Object value, Duration ttl) {
            boolean hasTtl = ttl != null && !ttl.isNegative();
            long ttlSeconds = hasTtl ? ttl.getSeconds() : -1L;
            Instant expiresAt = hasTtl ? Instant.now().plus(ttl) : null;
            return new CacheValue(key, type, value, ttlSeconds, expiresAt);
        }
    }
}
