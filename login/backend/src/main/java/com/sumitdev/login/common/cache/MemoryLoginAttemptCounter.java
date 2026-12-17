package com.sumitdev.login.common.cache;

import com.sumitdev.login.common.util.TokenHasher;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Sliding-window login attempt counter for local development and tests. */
@Component
@ConditionalOnProperty(name = "app.cache.mode", havingValue = "memory", matchIfMissing = true)
public class MemoryLoginAttemptCounter implements LoginAttemptCounter {
    private final Map<String, Deque<Long>> attemptsByPrincipal = new ConcurrentHashMap<>();
    private final CacheProperties properties;
    private final TokenHasher tokenHasher;
    private final Clock clock;

    /**
     * Creates an in-process attempt counter.
     *
     * @param properties sliding-window settings
     * @param tokenHasher principal-key hasher
     * @param clock application clock
     */
    public MemoryLoginAttemptCounter(CacheProperties properties, TokenHasher tokenHasher, Clock clock) {
        this.properties = properties;
        this.tokenHasher = tokenHasher;
        this.clock = clock;
    }

    @Override
    public long record(String principal) {
        long now = clock.millis();
        long earliest = now - properties.redis().loginAttemptWindow().toMillis();
        Deque<Long> attempts = attemptsByPrincipal.computeIfAbsent(
                tokenHasher.hash(principal), ignored -> new ArrayDeque<>());
        synchronized (attempts) {
            while (!attempts.isEmpty() && attempts.peekFirst() <= earliest) {
                attempts.removeFirst();
            }
            attempts.addLast(now);
            return attempts.size();
        }
    }
}
