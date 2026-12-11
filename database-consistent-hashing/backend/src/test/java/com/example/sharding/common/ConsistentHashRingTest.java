package com.example.sharding.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConsistentHashRingTest {

    @Test
    void hashesWithFirstEightBytesOfSha256() throws Exception {
        final byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest("user_42".getBytes(StandardCharsets.UTF_8));
        assertThat(new ConsistentHashRing().getHash("user_42"))
                .isEqualTo(ByteBuffer.wrap(digest).getLong());
    }

    @Test
    void ringRoutesDeterministicallyAndOnlyToConfiguredShards() {
        final ConsistentHashRing ring = new ConsistentHashRing(List.of("pg-shard-1", "pg-shard-2", "pg-shard-3"));
        for (int user = 1; user <= 10_000; user++) {
            final String key = "user_" + user;
            assertThat(ring.getShard(key)).isIn("pg-shard-1", "pg-shard-2", "pg-shard-3");
            assertThat(ring.getShard(key)).isEqualTo(ring.getShard(key));
        }
    }

    @Test
    void emptyRingCannotRoute() {
        assertThatThrownBy(() -> new ConsistentHashRing().getShard("user_1"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void populatedRingCannotBeMutatedAfterConstruction() {
        final ConsistentHashRing ring = new ConsistentHashRing(List.of("pg-shard-1"));
        assertThatThrownBy(() -> ring.addShard("pg-shard-2"))
                .isInstanceOf(IllegalStateException.class);
    }
}
