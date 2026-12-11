package com.example.sharding.common;

import java.time.Instant;

/**
 * A routing decision captured for the admin audit view.
 *
 * @param timestamp time of the operation
 * @param action    READ, WRITE, DUAL-WRITE or CUTOVER
 * @param userId    profile key, or null for a cluster operation
 * @param shardId   shard serving or receiving the operation
 * @param hashValue exact signed 64-bit consistent-hash value as text, or null
 * @param detail    concise description
 */
public record RoutingAuditEntry(
        Instant timestamp,
        String action,
        String userId,
        String shardId,
        String hashValue,
        String detail) {
}
