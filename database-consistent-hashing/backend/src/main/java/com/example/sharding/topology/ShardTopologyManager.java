package com.example.sharding.topology;

import com.example.sharding.common.ConsistentHashRing;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/** Coordinates topology changes through Redis JSON storage and Pub/Sub notifications. */
@Slf4j
@Service
public class ShardTopologyManager implements ApplicationRunner, MessageListener {

    public static final String CONFIG_KEY = "shard:ring:config";
    public static final String CHANNEL = "shard-ring-updates";
    private static final Set<String> AVAILABLE_SHARDS =
            Set.of("pg-shard-1", "pg-shard-2", "pg-shard-3", "pg-shard-4");

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final AtomicReference<RingState> currentState = new AtomicReference<>();
    private final ReentrantReadWriteLock operationLock = new ReentrantReadWriteLock(true);

    /**
     * Creates the topology manager.
     *
     * @param redis Redis operations
     * @param objectMapper JSON serializer
     */
    public ShardTopologyManager(final StringRedisTemplate redis, final ObjectMapper objectMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    @Override
    public void run(final ApplicationArguments args) {
        String configJson = redis.opsForValue().get(CONFIG_KEY);
        if (configJson == null || configJson.isBlank()) {
            final ShardRingConfig defaultConfig = new ShardRingConfig(
                    1,
                    ShardMode.NORMAL,
                    List.of("pg-shard-1", "pg-shard-2", "pg-shard-3"),
                    List.of("pg-shard-1", "pg-shard-2", "pg-shard-3"));
            configJson = serialize(defaultConfig);
            redis.opsForValue().set(CONFIG_KEY, configJson);
            log.info("Initialized default shard topology in Redis");
        }
        apply(parseAndValidate(configJson));
    }

    /**
     * Returns the current atomic topology snapshot.
     *
     * @return topology state
     * @throws IllegalStateException when startup has not loaded the topology yet
     */
    public RingState current() {
        final RingState state = currentState.get();
        if (state == null) {
            throw new IllegalStateException("Shard topology has not been initialized");
        }
        return state;
    }

    /**
     * Runs a database operation against one stable topology snapshot. The read lock prevents dual-write mode from
     * being enabled or cut over until operations that captured the previous ring have completed.
     *
     * @param operation operation to run with the current snapshot
     * @param <T> operation result type
     * @return operation result
     */
    public <T> T withStableState(final Function<RingState, T> operation) {
        operationLock.readLock().lock();
        try {
            return operation.apply(current());
        } finally {
            operationLock.readLock().unlock();
        }
    }

    /**
     * Persists and broadcasts a target ring update.
     *
     * @param targetShards new target shard list
     * @param mode         new mode
     * @return updated ring state
     */
    public synchronized RingState updateTarget(final List<String> targetShards, final ShardMode mode) {
        final RingState previous = current();
        final ShardRingConfig updated = new ShardRingConfig(
                previous.config().version() + 1,
                mode,
                previous.config().primaryShards(),
                List.copyOf(targetShards));
        return storeAndPublish(updated);
    }

    /**
     * Promotes target shards to the primary ring and returns to normal writes.
     *
     * @return cut-over ring state
     */
    public synchronized RingState cutover() {
        final RingState previous = current();
        final ShardRingConfig updated = new ShardRingConfig(
                previous.config().version() + 1,
                ShardMode.NORMAL,
                previous.config().targetShards(),
                previous.config().targetShards());
        return storeAndPublish(updated);
    }

    @Override
    public void onMessage(final Message message, final byte[] pattern) {
        final String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
        if (!CHANNEL.equals(channel)) {
            return;
        }
        operationLock.writeLock().lock();
        try {
            final String configJson = redis.opsForValue().get(CONFIG_KEY);
            if (configJson != null) {
                final ShardRingConfig config = parseAndValidate(configJson);
                final RingState state = currentState.get();
                if (state == null || config.version() > state.config().version()) {
                    apply(config);
                }
            }
        } catch (RuntimeException e) {
            log.error("Failed to apply shard topology update from Redis Pub/Sub", e);
        } finally {
            operationLock.writeLock().unlock();
        }
    }

    private RingState storeAndPublish(final ShardRingConfig config) {
        validate(config);
        final String configJson = serialize(config);
        operationLock.writeLock().lock();
        try {
            redis.opsForValue().set(CONFIG_KEY, configJson);
            apply(config);
        } finally {
            operationLock.writeLock().unlock();
        }
        redis.convertAndSend(CHANNEL, configJson);
        log.info("Published shard topology version {} in mode {}", config.version(), config.mode());
        return current();
    }

    private void apply(final ShardRingConfig config) {
        final RingState updated = new RingState(
                config,
                new ConsistentHashRing(config.primaryShards()),
                new ConsistentHashRing(config.targetShards()));
        currentState.set(updated);
        log.info("Applied shard topology version {} (mode={}, primary={}, target={})",
                config.version(), config.mode(), config.primaryShards(), config.targetShards());
    }

    private ShardRingConfig parseAndValidate(final String json) {
        try {
            final ShardRingConfig config = objectMapper.readValue(json, ShardRingConfig.class);
            validate(config);
            return config;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid shard topology JSON in Redis", e);
        }
    }

    private String serialize(final ShardRingConfig config) {
        try {
            return objectMapper.writeValueAsString(config);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize shard topology", e);
        }
    }

    private void validate(final ShardRingConfig config) {
        if (config == null || config.version() < 1 || config.mode() == null) {
            throw new IllegalArgumentException("Shard topology requires a positive version and a mode");
        }
        validateShardList(config.primaryShards(), "primaryShards");
        validateShardList(config.targetShards(), "targetShards");
    }

    private void validateShardList(final List<String> shards, final String field) {
        if (shards == null || shards.isEmpty()) {
            throw new IllegalArgumentException(field + " must contain at least one shard");
        }
        if (shards.stream().anyMatch(shard -> !AVAILABLE_SHARDS.contains(shard))) {
            throw new IllegalArgumentException(field + " contains an unknown shard");
        }
        if (shards.stream().distinct().count() != shards.size()) {
            throw new IllegalArgumentException(field + " must not contain duplicates");
        }
    }
}
