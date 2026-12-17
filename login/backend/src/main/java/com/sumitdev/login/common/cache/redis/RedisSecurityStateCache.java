package com.sumitdev.login.common.cache.redis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sumitdev.login.common.cache.CacheProperties;
import com.sumitdev.login.common.cache.SecurityStateCache;
import com.sumitdev.login.common.cache.UserSecurityState;
import com.sumitdev.login.common.util.TokenHasher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/** Redis-backed, failure-tolerant authentication cache. */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.cache.mode", havingValue = "redis")
public class RedisSecurityStateCache implements SecurityStateCache {
    private static final String USER_EMAIL_KEY = "login:security:user:email:";
    private static final String USER_ID_KEY = "login:security:user:id:";
    private static final String JWKS_KEY = "login:security:jwks";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final TokenHasher tokenHasher;
    private final CacheProperties properties;

    /**
     * Creates the Redis authentication cache.
     *
     * @param redisTemplate string Redis template
     * @param objectMapper JSON serializer
     * @param tokenHasher principal-key hasher
     * @param properties expiration settings
     */
    public RedisSecurityStateCache(StringRedisTemplate redisTemplate, ObjectMapper objectMapper,
                                   TokenHasher tokenHasher, CacheProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.tokenHasher = tokenHasher;
        this.properties = properties;
    }

    @Override
    public Optional<UserSecurityState> findUserByEmail(String email) {
        return findUser(USER_EMAIL_KEY + tokenHasher.hash(email));
    }

    @Override
    public Optional<UserSecurityState> findUserById(UUID userId) {
        return findUser(USER_ID_KEY + userId);
    }

    @Override
    public void putUser(UserSecurityState state) {
        try {
            String serialized = objectMapper.writeValueAsString(state);
            redisTemplate.opsForValue().set(USER_EMAIL_KEY + tokenHasher.hash(state.email()), serialized,
                    properties.redis().userSecurityStateTtl());
            redisTemplate.opsForValue().set(USER_ID_KEY + state.userId(), serialized,
                    properties.redis().userSecurityStateTtl());
        } catch (JsonProcessingException | RuntimeException exception) {
            log.warn("Unable to cache user security state; authentication will use the database");
        }
    }

    @Override
    public Optional<String> findJwksPayload() {
        try {
            return Optional.ofNullable(redisTemplate.opsForValue().get(JWKS_KEY));
        } catch (RuntimeException exception) {
            log.warn("Unable to read cached JWKS payload; the caller can use its source payload");
            return Optional.empty();
        }
    }

    @Override
    public void putJwksPayload(String payload) {
        try {
            redisTemplate.opsForValue().set(JWKS_KEY, payload, properties.redis().jwksTtl());
        } catch (RuntimeException exception) {
            log.warn("Unable to cache JWKS payload");
        }
    }

    private Optional<UserSecurityState> findUser(String key) {
        try {
            String serialized = redisTemplate.opsForValue().get(key);
            if (serialized == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(serialized, UserSecurityState.class));
        } catch (JsonProcessingException | RuntimeException exception) {
            log.warn("Unable to read cached user security state; authentication will use the database");
            return Optional.empty();
        }
    }
}
