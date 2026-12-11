package com.example.sharding.topology;

import java.util.List;

/**
 * Redis-persisted topology definition.
 *
 * @param version       monotonically increasing topology version
 * @param mode          normal or dual-write mode
 * @param primaryShards shards used to resolve reads and primary writes
 * @param targetShards  shards used for migration writes and after cutover
 */
public record ShardRingConfig(
        long version,
        ShardMode mode,
        List<String> primaryShards,
        List<String> targetShards) {

    /**
     * Copies the shard lists so a published topology cannot be changed through a caller-owned collection.
     */
    public ShardRingConfig {
        primaryShards = primaryShards == null ? null : List.copyOf(primaryShards);
        targetShards = targetShards == null ? null : List.copyOf(targetShards);
    }
}
