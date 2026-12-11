package com.example.sharding.admin.dto;

import com.example.sharding.topology.ShardMode;
import java.util.List;

/**
 * Topology fields exposed by the admin API.
 *
 * @param version       configuration version
 * @param mode          routing mode
 * @param primaryShards shards in the primary ring
 * @param targetShards  shards in the target ring
 */
public record TopologyStatus(long version, ShardMode mode, List<String> primaryShards, List<String> targetShards) {
}
