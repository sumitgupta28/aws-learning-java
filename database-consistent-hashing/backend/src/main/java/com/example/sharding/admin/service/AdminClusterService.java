package com.example.sharding.admin.service;

import com.example.sharding.admin.dto.ClusterStatusResponse;
import com.example.sharding.admin.dto.ShardStatus;
import com.example.sharding.admin.dto.TopologyStatus;
import com.example.sharding.common.RoutingAuditLog;
import com.example.sharding.migration.ShardMigrationService;
import com.example.sharding.topology.RingState;
import com.example.sharding.topology.ShardMode;
import com.example.sharding.topology.ShardTopologyManager;
import com.example.sharding.user.repository.UserProfileRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Aggregates current shard database and routing state for operator inspection. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminClusterService {

    private static final List<String> ALL_SHARDS =
            List.of("pg-shard-1", "pg-shard-2", "pg-shard-3", "pg-shard-4");

    private final UserProfileRepository repository;
    private final ShardTopologyManager topologyManager;
    private final ShardMigrationService migrationService;
    private final RoutingAuditLog auditLog;

    /**
     * Reads row counts and five sample users from each shard.
     *
     * @return current cluster state
     */
    public ClusterStatusResponse clusterStatus() {
        final RingState state = topologyManager.current();
        final List<ShardCount> counts = ALL_SHARDS.stream()
                .map(shardId -> new ShardCount(shardId, repository.jdbcTemplate(shardId)
                        .queryForObject("SELECT COUNT(*) FROM users", Long.class)))
                .toList();
        final long totalRows = counts.stream().mapToLong(ShardCount::rowCount).sum();

        final List<ShardStatus> statuses = counts.stream()
                .map(count -> toShardStatus(count, totalRows, state))
                .toList();
        final TopologyStatus topology = new TopologyStatus(
                state.config().version(),
                state.config().mode(),
                state.config().primaryShards(),
                state.config().targetShards());
        log.debug("Cluster status: version={} mode={} primary={} target={} counts={}",
                topology.version(), topology.mode(), topology.primaryShards(), topology.targetShards(), counts);
        return new ClusterStatusResponse(topology, statuses, migrationService.progress(), auditLog.recent());
    }

    private ShardStatus toShardStatus(final ShardCount count, final long totalRows, final RingState state) {
        final JdbcTemplate template = repository.jdbcTemplate(count.shardId());
        final List<String> samples = template.query(
                "SELECT user_id FROM users ORDER BY user_id LIMIT 5",
                (rs, rowNum) -> rs.getString("user_id"));
        final String status;
        if (state.config().primaryShards().contains(count.shardId())) {
            status = "PRIMARY";
        } else if (state.config().mode() == ShardMode.DUAL_WRITE
                && state.config().targetShards().contains(count.shardId())) {
            status = "TARGET / DUAL-WRITE";
        } else {
            status = "STANDBY";
        }
        final double share = totalRows == 0 ? 0 : count.rowCount() * 100.0 / totalRows;
        return new ShardStatus(count.shardId(), status, count.rowCount(), share, samples);
    }

    private record ShardCount(String shardId, long rowCount) {
    }
}
