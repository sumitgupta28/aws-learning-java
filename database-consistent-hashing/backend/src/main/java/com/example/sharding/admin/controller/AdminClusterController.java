package com.example.sharding.admin.controller;

import com.example.sharding.admin.dto.ClusterStatusResponse;
import com.example.sharding.admin.service.AdminClusterService;
import com.example.sharding.migration.CleanupResult;
import com.example.sharding.migration.MigrationProgress;
import com.example.sharding.migration.ShardMigrationService;
import com.example.sharding.topology.RingState;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Cluster status and online shard migration endpoints. */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminClusterController {

    private final AdminClusterService clusterService;
    private final ShardMigrationService migrationService;

    /**
     * Returns current ring, shard row counts, samples, migration progress and recent routing events.
     *
     * @return cluster snapshot
     */
    @Operation(summary = "Get cluster status")
    @ApiResponse(responseCode = "200", description = "Cluster status")
    @GetMapping("/cluster-status")
    public ClusterStatusResponse clusterStatus() {
        return clusterService.clusterStatus();
    }

    /**
     * Prepares scale-out by adding an inactive shard to the target ring.
     *
     * @param newShardId shard id, defaults to pg-shard-4
     * @return resulting topology
     */
    @Operation(summary = "Prepare scale-out")
    @ApiResponse(responseCode = "200", description = "Dual-write enabled")
    @PostMapping("/shards/prepare-add")
    public Map<String, Object> prepareAdd(
            @RequestParam(defaultValue = "pg-shard-4") final String newShardId) {
        return topologyResponse(migrationService.prepareScaleOut(newShardId));
    }

    /**
     * Prepares scale-in by removing a shard from the target ring.
     *
     * @param removeShardId shard id, defaults to pg-shard-3
     * @return resulting topology
     */
    @Operation(summary = "Prepare scale-in")
    @ApiResponse(responseCode = "200", description = "Dual-write enabled")
    @PostMapping("/shards/prepare-remove")
    public Map<String, Object> prepareRemove(
            @RequestParam(defaultValue = "pg-shard-3") final String removeShardId) {
        return topologyResponse(migrationService.prepareScaleIn(removeShardId));
    }

    /**
     * Runs the backfill synchronously while the status endpoint reports live progress.
     *
     * @return final progress snapshot
     */
    @Operation(summary = "Run backfill migration")
    @ApiResponse(responseCode = "200", description = "Backfill result")
    @PostMapping("/shards/migrate")
    public MigrationProgress migrate() {
        return migrationService.runBackfillMigration();
    }

    /**
     * Promotes the target ring after a completed backfill.
     *
     * @return resulting topology
     */
    @Operation(summary = "Cut over to target ring")
    @ApiResponse(responseCode = "200", description = "Cutover completed")
    @PostMapping("/shards/cutover")
    public Map<String, Object> cutover() {
        return topologyResponse(migrationService.cutover());
    }

    /**
     * Deletes data from non-owner shards after cutover.
     *
     * @return cleanup count
     */
    @Operation(summary = "Clean up orphaned rows")
    @ApiResponse(responseCode = "200", description = "Cleanup completed")
    @PostMapping("/shards/cleanup")
    public CleanupResult cleanup() {
        return migrationService.cleanupOrphanedRows();
    }

    private Map<String, Object> topologyResponse(final RingState state) {
        return Map.of(
                "version", state.config().version(),
                "mode", state.config().mode(),
                "primaryShards", state.config().primaryShards(),
                "targetShards", state.config().targetShards());
    }
}
