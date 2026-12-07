package com.example.redissentinel.cache.service;

import com.example.redissentinel.cache.dto.CacheDtos;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.DataType;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.core.DefaultTypedTuple;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RedisCacheService {

    private final StringRedisTemplate redis;

    public RedisCacheService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void put(String key, CacheDtos.RedisValueType type, Object value, Long ttlSeconds) {
        if (ttlSeconds != null && ttlSeconds <= 0) {
            throw new IllegalArgumentException("ttlSeconds must be greater than zero");
        }

        // Replace existing key cleanly to avoid WRONGTYPE or unintended list/set appending
        redis.delete(key);

        switch (type) {
            case STRING -> {
                String strVal = String.valueOf(value);
                if (ttlSeconds == null) {
                    redis.opsForValue().set(key, strVal);
                } else {
                    redis.opsForValue().set(key, strVal, Duration.ofSeconds(ttlSeconds));
                }
            }
            case HASH -> {
                Map<String, String> map = toStringMap(value);
                if (map.isEmpty()) throw new IllegalArgumentException("Hash value must be a non-empty JSON object");
                redis.opsForHash().putAll(key, map);
            }
            case LIST -> {
                List<String> list = toStringList(value);
                if (list.isEmpty()) throw new IllegalArgumentException("List value must be a non-empty JSON array");
                redis.opsForList().rightPushAll(key, list);
            }
            case SET -> {
                List<String> items = toStringList(value);
                if (items.isEmpty()) throw new IllegalArgumentException("Set value must be a non-empty JSON array");
                redis.opsForSet().add(key, items.toArray(new String[0]));
            }
            case ZSET -> {
                Set<ZSetOperations.TypedTuple<String>> tuples = toZSetTuples(value);
                if (tuples.isEmpty()) throw new IllegalArgumentException("ZSet value must be a non-empty array of {member, score}");
                redis.opsForZSet().add(key, tuples);
            }
            case STREAM -> {
                Map<String, String> fields = toStringMap(value);
                if (fields.isEmpty()) throw new IllegalArgumentException("Stream value must be a non-empty JSON object");
                redis.opsForStream().add(MapRecord.create(key, fields));
            }
        }

        if (type != CacheDtos.RedisValueType.STRING && ttlSeconds != null) {
            redis.expire(key, Duration.ofSeconds(ttlSeconds));
        }
    }

    public Optional<CacheDtos.CacheValue> get(String key) {
        DataType dataType = redis.type(key);
        if (dataType == null || dataType == DataType.NONE) {
            return Optional.empty();
        }

        CacheDtos.RedisValueType resolvedType = CacheDtos.RedisValueType.valueOf(dataType.code().toUpperCase());
        Object value = switch (dataType) {
            case STRING -> redis.opsForValue().get(key);
            case HASH -> redis.opsForHash().entries(key);
            case LIST -> redis.opsForList().range(key, 0, -1);
            case SET -> redis.opsForSet().members(key);
            case ZSET -> {
                Set<ZSetOperations.TypedTuple<String>> raw = redis.opsForZSet().rangeWithScores(key, 0, -1);
                yield raw == null ? List.of() : raw.stream()
                        .map(t -> Map.of(
                                "member", Objects.requireNonNullElse(t.getValue(), ""),
                                "score", Objects.requireNonNullElse(t.getScore(), 0.0)))
                        .toList();
            }
            case STREAM -> {
                List<MapRecord<String, Object, Object>> records = redis.opsForStream().range(key, Range.unbounded());
                yield records == null ? List.of() : records.stream()
                        .map(r -> Map.of("id", r.getId().getValue(), "fields", r.getValue()))
                        .toList();
            }
            default -> throw new UnsupportedOperationException("Unsupported Redis type: " + dataType);
        };

        return Optional.of(CacheDtos.CacheValue.from(key, resolvedType, value, ttl(key).orElse(null)));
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

    // --- Conversion Helpers ---

    private Map<String, String> toStringMap(Object value) {
        if (!(value instanceof Map<?, ?> rawMap)) {
            throw new IllegalArgumentException("Expected a JSON object for HASH/STREAM");
        }
        Map<String, String> result = new LinkedHashMap<>();
        rawMap.forEach((k, v) -> result.put(String.valueOf(k), v == null ? "" : String.valueOf(v)));
        return result;
    }

    private List<String> toStringList(Object value) {
        if (!(value instanceof Collection<?> rawList)) {
            throw new IllegalArgumentException("Expected a JSON array for LIST/SET");
        }
        return rawList.stream().map(v -> v == null ? "" : String.valueOf(v)).collect(Collectors.toList());
    }

    private Set<ZSetOperations.TypedTuple<String>> toZSetTuples(Object value) {
        if (!(value instanceof Collection<?> rawList)) {
            throw new IllegalArgumentException("Expected a JSON array of {member, score} objects for ZSET");
        }
        Set<ZSetOperations.TypedTuple<String>> tuples = new LinkedHashSet<>();
        for (Object item : rawList) {
            if (!(item instanceof Map<?, ?> entry) || !entry.containsKey("member") || !entry.containsKey("score")) {
                throw new IllegalArgumentException("Each ZSET item must contain 'member' and 'score'");
            }
            String member = String.valueOf(entry.get("member"));
            double score = Double.parseDouble(String.valueOf(entry.get("score")));
            tuples.add(new DefaultTypedTuple<>(member, score));
        }
        return tuples;
    }
}
