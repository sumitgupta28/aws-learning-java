package com.example.sharding.common;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Consistent hash ring using SHA-256 truncated to a signed 64-bit hash and 150 virtual nodes per shard.
 *
 * <p>Build a ring by adding shards before publishing it to readers. Topology changes create a new ring
 * instance, so a published ring is never mutated.</p>
 */
public final class ConsistentHashRing {

    private static final int VIRTUAL_NODES_PER_SHARD = 150;
    private final NavigableMap<Long, String> ring = new TreeMap<>();
    private boolean sealed;

    /**
     * Creates an empty ring.
     */
    public ConsistentHashRing() {
    }

    /**
     * Creates a ring populated with the specified shards.
     *
     * @param shardIds shard identifiers
     */
    public ConsistentHashRing(final List<String> shardIds) {
        this();
        shardIds.forEach(this::addShard);
        sealed = true;
    }

    /**
     * Adds 150 virtual nodes for a shard. Call only while building a ring, before publishing it to readers.
     *
     * @param shardId shard identifier
     */
    public void addShard(final String shardId) {
        if (sealed) {
            throw new IllegalStateException("A published hash ring cannot be mutated");
        }
        if (shardId == null || shardId.isBlank()) {
            throw new IllegalArgumentException("shardId must not be blank");
        }
        for (int vnode = 0; vnode < VIRTUAL_NODES_PER_SHARD; vnode++) {
            ring.put(getHash(shardId + "#vnode-" + vnode), shardId);
        }
    }

    /**
     * Resolves a key to the first shard clockwise on the ring.
     *
     * @param key key to route
     * @return the selected shard id
     */
    public String getShard(final String key) {
        if (ring.isEmpty()) {
            throw new IllegalStateException("Cannot route keys on an empty hash ring");
        }
        final var entry = ring.ceilingEntry(getHash(key));
        return (entry == null ? ring.firstEntry() : entry).getValue();
    }

    /**
     * Hashes a string with SHA-256 and uses the first 64 bits as a signed long.
     *
     * @param key value to hash
     * @return the first 64 bits of the SHA-256 digest
     */
    public long getHash(final String key) {
        if (key == null) {
            throw new IllegalArgumentException("key must not be null");
        }
        try {
            final byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(digest).getLong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
