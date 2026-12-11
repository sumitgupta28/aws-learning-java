package com.example.sharding.topology;

import com.example.sharding.common.ConsistentHashRing;

/**
 * Atomically published immutable topology snapshot.
 *
 * @param config     persisted configuration
 * @param primaryRing ring used for primary routing
 * @param targetRing  ring used for target routing
 */
public record RingState(ShardRingConfig config, ConsistentHashRing primaryRing, ConsistentHashRing targetRing) {
}
