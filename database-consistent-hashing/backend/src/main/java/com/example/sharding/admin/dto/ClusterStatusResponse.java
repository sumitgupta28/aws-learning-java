package com.example.sharding.admin.dto;

import com.example.sharding.common.RoutingAuditEntry;
import com.example.sharding.migration.MigrationProgress;
import java.util.List;

/**
 * Aggregated cluster state used by the operations dashboard.
 *
 * @param topology      current ring configuration
 * @param shards        database counts and samples
 * @param migration     last backfill progress
 * @param routingEvents newest routing audit events
 */
public record ClusterStatusResponse(
        TopologyStatus topology,
        List<ShardStatus> shards,
        MigrationProgress migration,
        List<RoutingAuditEntry> routingEvents) {
}
