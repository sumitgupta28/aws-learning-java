package com.example.redissentinel.cache.controller;

import com.example.redissentinel.cache.dto.CacheDtos;
import com.example.redissentinel.cache.service.RedisCacheService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/cache")
public class CacheController {
    private final RedisCacheService cache;

    public CacheController(RedisCacheService cache) {
        this.cache = cache;
    }

    @PutMapping("/{key}")
    public ResponseEntity<?> put(@PathVariable String key, @RequestBody CacheDtos.PutRequest request) {
        if (request.value() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "value is required"));
        }
        CacheDtos.RedisValueType type =
                request.type() != null ? request.type() : CacheDtos.RedisValueType.STRING;

        try {
            cache.put(key, type, request.value(), request.ttlSeconds());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }

        Duration ttl = cache.ttl(key).orElse(null);
        CacheDtos.CacheValue responseBody = CacheDtos.CacheValue.from(key, type, request.value(), ttl);
        return ResponseEntity.created(URI.create("/api/cache/" + key)).body(responseBody);
    }

    @GetMapping("/{key}")
    public ResponseEntity<?> get(@PathVariable String key) {
        return cache.get(key)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{key}")
    public ResponseEntity<?> delete(@PathVariable String key) {
        boolean deleted = cache.delete(key);
        return deleted
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
