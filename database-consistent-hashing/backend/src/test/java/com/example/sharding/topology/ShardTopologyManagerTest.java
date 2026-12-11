package com.example.sharding.topology;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class ShardTopologyManagerTest {

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ShardTopologyManager manager = new ShardTopologyManager(redis, new ObjectMapper());

    @Test
    void initializesDefaultConfigWhenRedisIsEmpty() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(ShardTopologyManager.CONFIG_KEY)).thenReturn(null);

        manager.run(mock(ApplicationArguments.class));

        assertThat(manager.current().config().primaryShards())
                .containsExactly("pg-shard-1", "pg-shard-2", "pg-shard-3");
        assertThat(manager.current().config().mode()).isEqualTo(ShardMode.NORMAL);
        verify(values).set(ShardTopologyManager.CONFIG_KEY,
                "{\"version\":1,\"mode\":\"NORMAL\",\"primaryShards\":[\"pg-shard-1\",\"pg-shard-2\","
                        + "\"pg-shard-3\"],\"targetShards\":[\"pg-shard-1\",\"pg-shard-2\",\"pg-shard-3\"]}");
    }

    @Test
    void targetUpdateBuildsAndPublishesNewTopology() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(ShardTopologyManager.CONFIG_KEY))
                .thenReturn("{\"version\":1,\"mode\":\"NORMAL\",\"primaryShards\":[\"pg-shard-1\","
                        + "\"pg-shard-2\",\"pg-shard-3\"],\"targetShards\":[\"pg-shard-1\","
                        + "\"pg-shard-2\",\"pg-shard-3\"]}");
        manager.run(mock(ApplicationArguments.class));

        final RingState updated = manager.updateTarget(
                List.of("pg-shard-1", "pg-shard-2", "pg-shard-3", "pg-shard-4"), ShardMode.DUAL_WRITE);

        assertThat(updated.config().version()).isEqualTo(2);
        assertThat(updated.config().mode()).isEqualTo(ShardMode.DUAL_WRITE);
        assertThat(updated.targetRing().getShard("user_100")).isIn(
                "pg-shard-1", "pg-shard-2", "pg-shard-3", "pg-shard-4");
    }
}
