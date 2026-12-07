package com.example.redissentinel.web;

import com.example.redissentinel.cache.CacheDtos.PutRequest;
import com.example.redissentinel.cache.RedisCacheService;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cache")
public class CacheController {
    private final RedisCacheService cache;

    public CacheController(RedisCacheService cache) {
        this.cache = cache;
    }

    @PutMapping("/{key}")
    public ResponseEntity<?> put(@PathVariable String key, @RequestBody PutRequest request) {
        if (request.value() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "value is required"));
        }
        try {
            cache.put(key, request.value(), request.ttlSeconds());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }

        Optional<Duration> ttl = cache.ttl(key);
        Instant expiresAt = ttl.map(duration -> Instant.now().plus(duration)).orElse(null);
        Map<String, Object> body = Map.of(
                "key", key,
                "value", request.value(),
                "ttlSeconds", ttl.map(Duration::getSeconds).orElse(-1L),
                "expiresAt", expiresAt == null ? "" : expiresAt.toString());
        return ResponseEntity.created(URI.create("/api/cache/" + key)).body(body);
    }

    @GetMapping("/{key}")
    public ResponseEntity<?> get(@PathVariable String key) {
        Optional<String> value = cache.get(key);
        if (value.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Optional<Duration> ttl = cache.ttl(key);
        return ResponseEntity.ok(Map.of(
                "key", key,
                "value", value.orElseThrow(),
                "ttlSeconds", ttl.map(Duration::getSeconds).orElse(-1L)));
    }

    @DeleteMapping("/{key}")
    public ResponseEntity<?> delete(@PathVariable String key) {
        boolean deleted = cache.delete(key);
        return deleted
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
