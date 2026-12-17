package com.sumitdev.login.common.cache;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** In-process cache intended for local development and isolated tests. */
@Component
@ConditionalOnProperty(name = "app.cache.mode", havingValue = "memory", matchIfMissing = true)
public class MemorySecurityStateCache implements SecurityStateCache {
    private static final String JWKS_KEY = "jwks";

    private final Map<String, TimedValue<UserSecurityState>> usersByEmail = new ConcurrentHashMap<>();
    private final Map<UUID, TimedValue<UserSecurityState>> usersById = new ConcurrentHashMap<>();
    private final Map<String, TimedValue<String>> payloads = new ConcurrentHashMap<>();
    private final CacheProperties properties;
    private final Clock clock;

    /**
     * Creates an in-memory cache.
     *
     * @param properties cache expiration settings
     * @param clock application clock
     */
    public MemorySecurityStateCache(CacheProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public Optional<UserSecurityState> findUserByEmail(String email) {
        return read(usersByEmail, email);
    }

    @Override
    public Optional<UserSecurityState> findUserById(UUID userId) {
        return read(usersById, userId);
    }

    @Override
    public void putUser(UserSecurityState state) {
        Instant expiresAt = clock.instant().plus(properties.redis().userSecurityStateTtl());
        TimedValue<UserSecurityState> value = new TimedValue<>(state, expiresAt);
        usersByEmail.put(state.email(), value);
        usersById.put(state.userId(), value);
    }

    @Override
    public Optional<String> findJwksPayload() {
        return read(payloads, JWKS_KEY);
    }

    @Override
    public void putJwksPayload(String payload) {
        payloads.put(JWKS_KEY, new TimedValue<>(payload,
                clock.instant().plus(properties.redis().jwksTtl())));
    }

    private <K, V> Optional<V> read(Map<K, TimedValue<V>> cache, K key) {
        TimedValue<V> entry = cache.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (!clock.instant().isBefore(entry.expiresAt())) {
            cache.remove(key, entry);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    private record TimedValue<T>(T value, Instant expiresAt) {
    }
}
