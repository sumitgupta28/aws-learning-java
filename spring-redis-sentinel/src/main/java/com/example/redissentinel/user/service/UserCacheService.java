package com.example.redissentinel.user.service;

import com.example.redissentinel.user.domain.User;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

@Slf4j
@Service
public class UserCacheService {
    public static final Duration USER_TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public UserCacheService(StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public void put(User user) {
        String key = cacheKey(user.getId());
        try {
            CachedUser cached = new CachedUser(user.getId(), user.getName(), user.getEmail());
            redis.opsForValue().set(key, objectMapper.writeValueAsString(cached), USER_TTL);
            log.debug("Redis: cached user id={} under key={} ttl={}", user.getId(), key, USER_TTL);
        } catch (JsonProcessingException e) {
            log.error("Redis: could not serialize user id={} for key={}", user.getId(), key, e);
            throw new IllegalStateException("Could not serialize user cache value", e);
        } catch (RuntimeException e) {
            log.error("Redis: could not write user id={} under key={}", user.getId(), key, e);
            throw e;
        }
    }

    public Optional<User> get(Long id) {
        String key = cacheKey(id);
        String json;
        try {
            json = redis.opsForValue().get(key);
        } catch (RuntimeException e) {
            log.error("Redis: cache read failed for key={}; treating as cache miss", key, e);
            return Optional.empty();
        }

        if (json == null) {
            log.debug("Redis: cache miss for key={}", key);
            return Optional.empty();
        }

        try {
            CachedUser cached = objectMapper.readValue(json, CachedUser.class);
            log.debug("Redis: cache hit for key={} userId={}", key, cached.id());
            return Optional.of(new CachedEntity(cached.id(), cached.name(), cached.email()));
        } catch (JsonProcessingException e) {
            redis.delete(key);
            log.warn("Redis: removed invalid cached value for key={}", key, e);
            return Optional.empty();
        }
    }

    public void delete(Long id) {
        String key = cacheKey(id);
        try {
            Boolean deleted = redis.delete(key);
            log.debug("Redis: evicted key={} deleted={}", key, Boolean.TRUE.equals(deleted));
        } catch (RuntimeException e) {
            log.error("Redis: could not evict key={}", key, e);
            throw e;
        }
    }

    private String cacheKey(Long id) {
        return "user:" + id;
    }

    private record CachedUser(Long id, String name, String email) {
    }

    private static class CachedEntity extends User {
        private final Long id;

        private CachedEntity(Long id, String name, String email) {
            super(name, email);
            this.id = id;
        }

        @Override
        public Long getId() {
            return id;
        }
    }
}
