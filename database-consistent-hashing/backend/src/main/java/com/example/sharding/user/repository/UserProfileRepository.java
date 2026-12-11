package com.example.sharding.user.repository;

import com.example.sharding.common.RoutingAuditLog;
import com.example.sharding.topology.RingState;
import com.example.sharding.topology.ShardMode;
import com.example.sharding.topology.ShardTopologyManager;
import com.example.sharding.user.domain.UserProfile;
import com.example.sharding.user.dto.UserProfileResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Routes profile reads and writes to the PostgreSQL shard selected by the current consistent hash ring. */
@Slf4j
@Repository
public class UserProfileRepository {

    private static final String UPSERT_SQL = """
            INSERT INTO users (user_id, username, email, updated_at)
            VALUES (?, ?, ?, NOW())
            ON CONFLICT (user_id) DO UPDATE
            SET username = EXCLUDED.username, email = EXCLUDED.email, updated_at = NOW()
            """;
    private static final RowMapper<UserProfile> PROFILE_ROW_MAPPER = (rs, rowNum) ->
            new UserProfile(rs.getString("user_id"), rs.getString("username"), rs.getString("email"));

    private final Map<String, JdbcTemplate> jdbcTemplates;
    private final ShardTopologyManager topologyManager;
    private final RoutingAuditLog auditLog;

    /**
     * Creates the routed repository.
     *
     * @param jdbcTemplates templates keyed by shard id
     * @param topologyManager atomic ring state provider
     * @param auditLog bounded routing audit log
     */
    public UserProfileRepository(
            @Qualifier("shardJdbcTemplates") final Map<String, JdbcTemplate> jdbcTemplates,
            final ShardTopologyManager topologyManager,
            final RoutingAuditLog auditLog) {
        this.jdbcTemplates = jdbcTemplates;
        this.topologyManager = topologyManager;
        this.auditLog = auditLog;
    }

    /**
     * Resolves the current primary shard and fetches a profile.
     *
     * @param userId profile key
     * @return profile and routing metadata, if it exists
     */
    public Optional<UserProfileResponse> findById(final String userId) {
        final long startedAt = System.nanoTime();
        return topologyManager.withStableState(state -> findById(userId, startedAt, state));
    }

    private Optional<UserProfileResponse> findById(
            final String userId, final long startedAt, final RingState state) {
        final long hashValue = state.primaryRing().getHash(userId);
        final String shardId = state.primaryRing().getShard(userId);
        log.debug("Routing profile read: userId={} shard={} hash={} topologyVersion={} mode={}",
                userId, shardId, hashValue, state.config().version(), state.config().mode());
        try {
            final UserProfile profile = jdbcTemplate(shardId).queryForObject(
                    "SELECT user_id, username, email FROM users WHERE user_id = ?",
                    PROFILE_ROW_MAPPER,
                    userId);
            final long latencyMs = elapsedMillis(startedAt);
            auditLog.record("READ", userId, shardId, Long.toString(hashValue), "Profile read from primary shard");
            return Optional.of(response(profile, shardId, hashValue, latencyMs));
        } catch (EmptyResultDataAccessException e) {
            auditLog.record("READ", userId, shardId, Long.toString(hashValue), "Profile not found on primary shard");
            return Optional.empty();
        }
    }

    /**
     * Saves a profile to the primary shard and, while migration is active, its target shard.
     *
     * @param profile profile to save
     * @return profile and primary-write routing metadata
     */
    public UserProfileResponse save(final UserProfile profile) {
        final long startedAt = System.nanoTime();
        return topologyManager.withStableState(state -> save(profile, startedAt, state));
    }

    private UserProfileResponse save(final UserProfile profile, final long startedAt, final RingState state) {
        final long hashValue = state.primaryRing().getHash(profile.userId());
        final String primaryShard = state.primaryRing().getShard(profile.userId());
        log.debug("Routing profile write: userId={} primaryShard={} hash={} topologyVersion={} mode={}",
                profile.userId(), primaryShard, hashValue, state.config().version(), state.config().mode());

        jdbcTemplate(primaryShard).update(
                UPSERT_SQL, profile.userId(), profile.username(), profile.email());
        auditLog.record("WRITE", profile.userId(), primaryShard, Long.toString(hashValue), "Primary profile upsert");

        if (state.config().mode() == ShardMode.DUAL_WRITE) {
            final String targetShard = state.targetRing().getShard(profile.userId());
            if (!targetShard.equals(primaryShard)) {
                log.debug("Dual-writing profile: userId={} targetShard={} topologyVersion={}",
                            profile.userId(), targetShard, state.config().version());
                jdbcTemplate(targetShard).update(
                        UPSERT_SQL, profile.userId(), profile.username(), profile.email());
                auditLog.record("DUAL-WRITE", profile.userId(), targetShard, Long.toString(hashValue),
                        "Target profile upsert during migration");
            }
        }
        return response(profile, primaryShard, hashValue, elapsedMillis(startedAt));
    }

    /**
     * Seeds deterministic demo profiles {@code user_1} through {@code user_N}.
     *
     * @param count number of profiles to create or update
     * @return number of profiles processed
     */
    public int seedUsers(final int count) {
        if (count < 1 || count > 100_000) {
            throw new IllegalArgumentException("count must be between 1 and 100000");
        }
        for (int userNumber = 1; userNumber <= count; userNumber++) {
            save(new UserProfile(
                    "user_" + userNumber,
                    "Demo User " + userNumber,
                    "user" + userNumber + "@example.com"));
        }
        return count;
    }

    /**
     * Returns the named shard template or reports invalid topology/configuration explicitly.
     *
     * @param shardId shard identifier
     * @return JDBC template for the shard
     */
    public JdbcTemplate jdbcTemplate(final String shardId) {
        final JdbcTemplate template = jdbcTemplates.get(shardId);
        if (template == null) {
            throw new IllegalStateException("No JdbcTemplate is configured for shard " + shardId);
        }
        return template;
    }

    /**
     * Returns the configured shard JDBC templates.
     *
     * @return immutable shard-to-template map
     */
    public Map<String, JdbcTemplate> jdbcTemplates() {
        return jdbcTemplates;
    }

    private UserProfileResponse response(
            final UserProfile profile, final String shardId, final long hashValue, final long latencyMs) {
        return new UserProfileResponse(
                profile.userId(), profile.username(), profile.email(), shardId, Long.toString(hashValue), latencyMs);
    }

    private long elapsedMillis(final long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
