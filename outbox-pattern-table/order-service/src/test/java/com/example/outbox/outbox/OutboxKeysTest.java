package com.example.outbox.outbox;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxKeysTest {

    @Test
    void shardIsStableAndInRange() {
        String id = UUID.randomUUID().toString();
        int shard = OutboxKeys.shardOf(id, 4);
        assertThat(shard).isBetween(0, 3).isEqualTo(OutboxKeys.shardOf(id, 4));
    }

    @Test
    void shardHandlesNegativeHashCodes() {
        IntStream.range(0, 1_000).mapToObj(i -> UUID.randomUUID().toString())
                .forEach(id -> assertThat(OutboxKeys.shardOf(id, 4)).isBetween(0, 3));
    }

    @Test
    void keyFormat() {
        assertThat(OutboxKeys.aggregationTypeStatus("Order", OutboxEventStatus.READY, 2)).isEqualTo("Order#READY#2");
    }
}
