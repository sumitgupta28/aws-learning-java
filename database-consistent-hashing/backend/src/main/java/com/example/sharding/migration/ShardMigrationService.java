package com.example.sharding.migration;

import com.example.sharding.common.RoutingAuditLog;
import com.example.sharding.topology.RingState;
import com.example.sharding.topology.ShardMode;
import com.example.sharding.topology.ShardTopologyManager;
import com.example.sharding.user.domain.UserProfile;
import com.example.sharding.user.repository.UserProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

/** Coordinates safe dual-write, backfill, cutover and orphan cleanup operations. */
@Slf4j
@Service
public class ShardMigrationService {

    private static final RowMapper<UserProfile> PROFILE_ROW_MAPPER = (rs, rowNum) ->
            new UserProfile(rs.getString("user_id"), rs.getString("username"), rs.getString("email"));

    private final UserProfileRepository repository;
    private final ShardTopologyManager topologyManager;
    private final RoutingAuditLog auditLog;
    private final Clock clock;
    private final AtomicReference<MigrationProgress> progress =
            new AtomicReference<>(MigrationProgress.idle());
    private final AtomicBoolean migrationRunning = new AtomicBoolean();

    /**
     * Creates the migration service.
     *
     * @param repository routed data access and shard template lookup
     * @param topologyManager atomic topology manager
     * @param auditLog bounded routing audit log
     * @param clock application clock
     */
    public ShardMigrationService(
            final UserProfileRepository repository,
            final ShardTopologyManager topologyManager,
            final RoutingAuditLog auditLog,
            final Clock clock) {
        this.repository = repository;
        this.topologyManager = topologyManager;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /**
     * Adds an inactive shard to the target ring and enables dual writes.
     *
     * @param newShardId shard to add
     * @return updated topology
     */
    public synchronized RingState prepareScaleOut(final String newShardId) {
        final RingState state = requireNormalMode();
        if (!repository.jdbcTemplates().containsKey(newShardId)) {
            throw new IllegalArgumentException("Unknown shard: " + newShardId);
        }
        if (state.config().primaryShards().contains(newShardId)) {
            throw new IllegalArgumentException(newShardId + " is already a primary shard");
        }
        final List<String> targetShards = new ArrayList<>(state.config().primaryShards());
        targetShards.add(newShardId);
        progress.set(MigrationProgress.idle());
        final RingState updated = topologyManager.updateTarget(targetShards, ShardMode.DUAL_WRITE);
        log.info("Scale-out prepared: addedShard={} topologyVersion={} primary={} target={}",
                newShardId, updated.config().version(), updated.config().primaryShards(), updated.config().targetShards());
        auditLog.record("DUAL-WRITE", null, newShardId, null, "Scale-out prepared; target ring enabled");
        return updated;
    }

    /**
     * Removes an existing shard from the target ring and enables dual writes.
     *
     * @param removeShardId shard to remove
     * @return updated topology
     */
    public synchronized RingState prepareScaleIn(final String removeShardId) {
        final RingState state = requireNormalMode();
        if (!state.config().primaryShards().contains(removeShardId)) {
            throw new IllegalArgumentException(removeShardId + " is not a primary shard");
        }
        if (state.config().primaryShards().size() <= 1) {
            throw new IllegalArgumentException("At least one primary shard must remain");
        }
        final List<String> targetShards = state.config().primaryShards().stream()
                .filter(shardId -> !shardId.equals(removeShardId))
                .toList();
        progress.set(MigrationProgress.idle());
        final RingState updated = topologyManager.updateTarget(targetShards, ShardMode.DUAL_WRITE);
        log.info("Scale-in prepared: removedShard={} topologyVersion={} primary={} target={}",
                removeShardId, updated.config().version(), updated.config().primaryShards(), updated.config().targetShards());
        auditLog.record("DUAL-WRITE", null, removeShardId, null, "Scale-in prepared; target ring excludes shard");
        return updated;
    }

    /**
     * Copies rows to their target-ring owner while normal writes continue to use both rings.
     *
     * @return final progress snapshot
     */
    public MigrationProgress runBackfillMigration() {
        if (!migrationRunning.compareAndSet(false, true)) {
            throw new IllegalStateException("A backfill migration is already running");
        }
        final RingState state = topologyManager.current();
        if (state.config().mode() != ShardMode.DUAL_WRITE) {
            migrationRunning.set(false);
            throw new IllegalStateException("Prepare a scale operation before running the backfill");
        }

        final Instant startedAt = Instant.now(clock);
        long rowsTotal = 0;
        long rowsScanned = 0;
        long rowsMoved = 0;
        progress.set(new MigrationProgress(0, 0, 0, "RUNNING", null, startedAt, null));
        log.info(
                "Starting shard backfill from {} to {}",
                state.config().primaryShards(),
                state.config().targetShards());
        try {
            final List<ProfileOnShard> sourceRows = new ArrayList<>();
            for (final String sourceShard : state.config().primaryShards()) {
                final List<UserProfile> profiles = repository.jdbcTemplate(sourceShard).query(
                        "SELECT user_id, username, email FROM users", PROFILE_ROW_MAPPER);
                rowsTotal += profiles.size();
                profiles.stream().map(profile -> new ProfileOnShard(sourceShard, profile)).forEach(sourceRows::add);
            }
            progress.set(new MigrationProgress(rowsTotal, 0, 0, "RUNNING", null, startedAt, null));
            for (final ProfileOnShard sourceRow : sourceRows) {
                final String sourceShard = sourceRow.shardId();
                final UserProfile profile = sourceRow.profile();
                rowsScanned++;
                final String targetShard = state.targetRing().getShard(profile.userId());
                if (!targetShard.equals(sourceShard)) {
                    final int inserted = repository.jdbcTemplate(targetShard).update("""
                            INSERT INTO users (user_id, username, email, updated_at)
                            VALUES (?, ?, ?, NOW())
                            ON CONFLICT (user_id) DO NOTHING
                            """, profile.userId(), profile.username(), profile.email());
                    rowsMoved += inserted;
                    if (inserted > 0) {
                        auditLog.record("DUAL-WRITE", profile.userId(), targetShard,
                                Long.toString(state.targetRing().getHash(profile.userId())),
                                "Backfill copied profile");
                    }
                }
                progress.set(new MigrationProgress(
                        rowsTotal, rowsScanned, rowsMoved, "RUNNING", null, startedAt, null));
            }
            final MigrationProgress completed = new MigrationProgress(
                    rowsTotal, rowsScanned, rowsMoved, "COMPLETED", null, startedAt, Instant.now(clock));
            progress.set(completed);
            log.info("Shard backfill completed: scanned {}, moved {}", rowsScanned, rowsMoved);
            return completed;
        } catch (RuntimeException e) {
            final MigrationProgress failed = new MigrationProgress(
                    rowsTotal, rowsScanned, rowsMoved, "FAILED", e.getMessage(), startedAt, Instant.now(clock));
            progress.set(failed);
            log.error("Shard backfill failed after scanning {} rows", rowsScanned, e);
            throw e;
        } finally {
            migrationRunning.set(false);
        }
    }

    /**
     * Promotes the target ring after a completed backfill.
     *
     * @return cutover topology
     */
    public synchronized RingState cutover() {
        final RingState state = topologyManager.current();
        if (state.config().mode() != ShardMode.DUAL_WRITE) {
            throw new IllegalStateException("No dual-write migration is active");
        }
        if (!"COMPLETED".equals(progress.get().status())) {
            throw new IllegalStateException("Backfill must complete successfully before cutover");
        }
        final RingState updated = topologyManager.cutover();
        log.info("Migration cutover completed: topologyVersion={} mode={} primary={} target={}",
                updated.config().version(), updated.config().mode(),
                updated.config().primaryShards(), updated.config().targetShards());
        auditLog.record("CUTOVER", null, null, null,
                "Primary ring switched to topology version " + updated.config().version());
        return updated;
    }

    /**
     * Deletes rows from shards that are not owners in the current primary ring.
     *
     * @return number of rows deleted
     */
    public synchronized CleanupResult cleanupOrphanedRows() {
        final RingState state = topologyManager.current();
        if (state.config().mode() != ShardMode.NORMAL) {
            throw new IllegalStateException("Cleanup is allowed only after cutover");
        }
        long deleted = 0;
        for (final String shardId : repository.jdbcTemplates().keySet()) {
            final List<String> userIds = repository.jdbcTemplate(shardId).query(
                    "SELECT user_id FROM users", (rs, rowNum) -> rs.getString("user_id"));
            for (final String userId : userIds) {
                if (!shardId.equals(state.primaryRing().getShard(userId))) {
                    deleted += repository.jdbcTemplate(shardId)
                            .update("DELETE FROM users WHERE user_id = ?", userId);
                }
            }
        }
        auditLog.record("CUTOVER", null, null, null, "Cleanup deleted " + deleted + " orphaned rows");
        log.info("Orphan cleanup removed {} rows", deleted);
        return new CleanupResult(deleted);
    }

    /**
     * Returns the latest backfill progress.
     *
     * @return immutable progress snapshot
     */
    public MigrationProgress progress() {
        return progress.get();
    }

    private RingState requireNormalMode() {
        final RingState state = topologyManager.current();
        if (state.config().mode() != ShardMode.NORMAL) {
            throw new IllegalStateException("A shard migration is already active");
        }
        return state;
    }

    private record ProfileOnShard(String shardId, UserProfile profile) {
    }
}
