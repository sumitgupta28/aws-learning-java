package com.example.paginationlab.repository;

import com.example.paginationlab.dto.TransactionDto;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Executes the strategy-specific SQL required to expose true LIMIT/OFFSET and tuple-seek behavior.
 */
@Repository
public class PaginationTransactionRepository {

    private static final String SELECT_COLUMNS = """
            SELECT id, public_id, customer_email, category, status, amount, description, created_at
            FROM order_transactions
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    /**
     * Creates the native pagination repository.
     *
     * @param jdbcTemplate named-parameter JDBC template
     */
    public PaginationTransactionRepository(final NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Runs a direct SQL LIMIT/OFFSET query.
     *
     * @return query SQL and matching rows
     */
    public QueryResult findOffset(final long offset, final int limit, final String search, final String category,
                                  final String status, final String sortColumn, final String sortDirection) {
        final MapSqlParameterSource parameters = filters(search, category, status)
                .addValue("offset", offset)
                .addValue("queryLimit", limit);
        final String sql = SELECT_COLUMNS + where(search, category, status)
                + " ORDER BY " + sortColumn + " " + sortDirection + " LIMIT :queryLimit OFFSET :offset";
        return query(sql, parameters);
    }

    /**
     * Counts all rows matching the supplied filters.
     *
     * @return matching row count
     */
    public long count(final String search, final String category, final String status) {
        final String sql = "SELECT COUNT(*) FROM order_transactions" + where(search, category, status);
        return jdbcTemplate.queryForObject(sql, filters(search, category, status), Long.class);
    }

    /**
     * Runs a cursor tuple comparison query.
     *
     * @return query SQL and matching rows
     */
    public QueryResult findCursor(final Instant cursorTime, final Long cursorId, final boolean previous,
                                  final int limitPlusOne, final String search, final String category,
                                  final String status) {
        final MapSqlParameterSource parameters = filters(search, category, status)
                .addValue("cursorTime", Timestamp.from(cursorTime != null ? cursorTime : Instant.now()))
                .addValue("cursorId", cursorId != null ? cursorId : 0L)
                .addValue("queryLimit", limitPlusOne);
        final String cursorClause = cursorTime == null ? ""
                : " AND (created_at, id) " + (previous ? ">" : "<") + " (:cursorTime, :cursorId)";
        final String order = previous ? "ASC" : "DESC";
        final String sql = SELECT_COLUMNS + where(search, category, status) + cursorClause
                + " ORDER BY created_at " + order + ", id " + order + " LIMIT :queryLimit";
        return query(sql, parameters);
    }

    /**
     * Runs an indexed keyset seek over the sequential id.
     *
     * @return query SQL and matching rows
     */
    public QueryResult findKeyset(final Long sinceId, final Long beforeId, final int limitPlusOne,
                                  final String search, final String category, final String status) {
        final boolean backwards = beforeId != null;
        final MapSqlParameterSource parameters = filters(search, category, status)
                .addValue("boundaryId", backwards ? beforeId : sinceId)
                .addValue("queryLimit", limitPlusOne);
        final String sql = SELECT_COLUMNS + where(search, category, status)
                + " AND id " + (backwards ? "<" : ">") + " :boundaryId"
                + " ORDER BY id " + (backwards ? "DESC" : "ASC") + " LIMIT :queryLimit";
        return query(sql, parameters);
    }

    /**
     * Runs a bounded chronological query with an optional tuple tie-breaker.
     *
     * @return query SQL and matching rows
     */
    public QueryResult findTimeWindow(final Instant startTime, final Instant endTime, final Instant cursorTime,
                                      final Long tieBreakerId, final int limitPlusOne, final String search,
                                      final String category, final String status) {
        final MapSqlParameterSource parameters = filters(search, category, status)
                .addValue("startTime", Timestamp.from(startTime))
                .addValue("endTime", Timestamp.from(endTime))
                .addValue("cursorTime", Timestamp.from(cursorTime))
                .addValue("tieBreakerId", tieBreakerId)
                .addValue("queryLimit", limitPlusOne);
        final String boundary = tieBreakerId == null
                ? " AND created_at <= :cursorTime"
                : " AND (created_at, id) < (:cursorTime, :tieBreakerId)";
        final String sql = SELECT_COLUMNS + where(search, category, status)
                + " AND created_at >= :startTime AND created_at <= :endTime" + boundary
                + " ORDER BY created_at DESC, id DESC LIMIT :queryLimit";
        return query(sql, parameters);
    }

    /**
     * Builds and explains a representative paginated query without returning its rows.
     *
     * @return compact PostgreSQL plan summary
     */
    public List<String> explainOffset(final long offset, final int limit, final String search, final String category,
                                      final String status, final String sortColumn, final String sortDirection) {
        final MapSqlParameterSource parameters = filters(search, category, status)
                .addValue("offset", offset)
                .addValue("queryLimit", limit);
        final String sql = SELECT_COLUMNS + where(search, category, status)
                + " ORDER BY " + sortColumn + " " + sortDirection + " LIMIT :queryLimit OFFSET :offset";
        return explainAnalyze(sql, parameters.getValues());
    }

    /**
     * Returns a compact textual plan summary for one already-generated query.
     *
     * @param sql SQL text with named parameters
     * @param parameters parameter values
     * @return selected execution plan lines
     */
    public List<String> explainAnalyze(final String sql, final Map<String, ?> parameters) {
        final List<Map<String, Object>> rows = jdbcTemplate.queryForList("EXPLAIN (ANALYZE, BUFFERS) " + sql,
                parameters);
        return rows.stream()
                .map(row -> String.valueOf(row.values().iterator().next()).trim())
                .limit(8)
                .toList();
    }

    /** Result bundle preserving the exact query and values used for diagnostics. */
    public record QueryResult(String sql, Map<String, Object> parameters, List<TransactionDto> rows) {
    }

    private QueryResult query(final String sql, final MapSqlParameterSource source) {
        final List<TransactionDto> rows = jdbcTemplate.query(sql, source, this::mapRow);
        return new QueryResult(sql, source.getValues(), rows);
    }

    private MapSqlParameterSource filters(final String search, final String category, final String status) {
        return new MapSqlParameterSource()
                .addValue("search", normalize(search) == null ? null : "%" + normalize(search) + "%")
                .addValue("category", normalizeUpper(category))
                .addValue("status", normalizeUpper(status));
    }

    private String where(final String search, final String category, final String status) {
        final List<String> predicates = new ArrayList<>();
        if (normalize(search) != null) {
            predicates.add("LOWER(customer_email) LIKE LOWER(:search)");
        }
        if (normalize(category) != null) {
            predicates.add("category = :category");
        }
        if (normalize(status) != null) {
            predicates.add("status = :status");
        }
        return predicates.isEmpty() ? " WHERE TRUE" : " WHERE " + String.join(" AND ", predicates);
    }

    private TransactionDto mapRow(final ResultSet resultSet, final int rowNum) throws SQLException {
        return new TransactionDto(
                resultSet.getLong("id"),
                resultSet.getObject("public_id", UUID.class),
                resultSet.getString("customer_email"),
                resultSet.getString("category"),
                resultSet.getString("status"),
                resultSet.getBigDecimal("amount"),
                resultSet.getString("description"),
                resultSet.getObject("created_at", java.time.OffsetDateTime.class).toInstant()
        );
    }

    private String normalize(final String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String normalizeUpper(final String value) {
        final String normalized = normalize(value);
        return normalized == null ? null : normalized.toUpperCase();
    }
}
