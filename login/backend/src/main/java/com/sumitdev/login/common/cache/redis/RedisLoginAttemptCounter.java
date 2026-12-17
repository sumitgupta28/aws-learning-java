package com.sumitdev.login.common.cache.redis;

import com.sumitdev.login.common.cache.CacheProperties;
import com.sumitdev.login.common.cache.LoginAttemptCounter;
import com.sumitdev.login.common.util.TokenHasher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/** Redis sorted-set implementation of a sliding-window login counter. */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.cache.mode", havingValue = "redis")
public class RedisLoginAttemptCounter implements LoginAttemptCounter {
    private static final String KEY_PREFIX = "login:attempts:";
    private static final String SCRIPT = """
            local earliest = tonumber(ARGV[1]) - tonumber(ARGV[3])
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', earliest)
            redis.call('ZADD', KEYS[1], ARGV[1], ARGV[2])
            redis.call('PEXPIRE', KEYS[1], ARGV[3])
            return redis.call('ZCARD', KEYS[1])
            """;

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> script;
    private final CacheProperties properties;
    private final TokenHasher tokenHasher;
    private final Clock clock;

    /**
     * Creates the Redis login-attempt counter.
     *
     * @param redisTemplate Redis template
     * @param properties sliding-window settings
     * @param tokenHasher principal-key hasher
     * @param clock application clock
     */
    public RedisLoginAttemptCounter(StringRedisTemplate redisTemplate, CacheProperties properties,
                                    TokenHasher tokenHasher, Clock clock) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.tokenHasher = tokenHasher;
        this.clock = clock;
        this.script = new DefaultRedisScript<>(SCRIPT, Long.class);
    }

    @Override
    public long record(String principal) {
        try {
            long windowMillis = properties.redis().loginAttemptWindow().toMillis();
            Long result = redisTemplate.execute(script,
                    List.of(KEY_PREFIX + tokenHasher.hash(principal)),
                    Long.toString(clock.millis()), UUID.randomUUID().toString(), Long.toString(windowMillis));
            return result == null ? 0 : result;
        } catch (RuntimeException exception) {
            log.warn("Unable to record login attempt in Redis; authentication will continue");
            return 0;
        }
    }
}
