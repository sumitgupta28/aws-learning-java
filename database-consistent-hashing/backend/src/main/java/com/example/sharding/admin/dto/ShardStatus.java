package com.example.sharding.admin.dto;

import java.util.List;

/**
 * Live database details for one shard.
 *
 * @param shardId         shard identifier
 * @param status          PRIMARY, TARGET / DUAL-WRITE or STANDBY
 * @param rowCount        number of profile rows
 * @param sharePercentage percentage of all shard rows on this shard
 * @param sampleUserIds   up to five profile ids
 */
public record ShardStatus(
        String shardId,
        String status,
        long rowCount,
        double sharePercentage,
        List<String> sampleUserIds) {
}
