package com.example.paginationlab.repository;

import com.example.paginationlab.dto.GraphqlCursorPayload;
import com.example.paginationlab.dto.TransactionDto;
import com.example.paginationlab.dto.TransactionFilterInput;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Executes projected and cursor-aware SQL for GraphQL transaction fields. */
@Repository
public class GraphqlTransactionRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    /**
     * Creates the GraphQL JDBC repository.
     *
     * @param jdbcTemplate Spring named JDBC template
     */
    public GraphqlTransactionRepository(final NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Runs a connection or flexible cursor query with only required columns.
     *
     * @return query rows and diagnostics
     */
    public QueryResult findCursor(final TransactionFilterInput filter, final List<String> requestedColumns,
                                  final String sortColumn, final String sortField, final String sortDirection,
                                  final GraphqlCursorPayload after, final GraphqlCursorPayload before,
                                  final boolean backwards, final int queryLimit) {
        final List<String> columns = projection(requestedColumns, sortColumn);
        final MapSqlParameterSource parameters = filters(filter).addValue("queryLimit", queryLimit);
        final List<String> predicates = filterPredicates(filter);
        addBoundary(predicates, parameters, after, sortColumn, sortField, sortDirection, false);
        addBoundary(predicates, parameters, before, sortColumn, sortField, sortDirection, true);
        final String effectiveDirection = backwards ? opposite(sortDirection) : sortDirection;
        final String sql = "SELECT " + String.join(", ", columns) + " FROM order_transactions WHERE "
                + (predicates.isEmpty() ? "TRUE" : String.join(" AND ", predicates))
                + " ORDER BY " + sortColumn + " " + effectiveDirection + secondaryOrder(sortColumn, effectiveDirection)
                + " LIMIT :queryLimit";
        return query(sql, parameters, columns);
    }

    /** Runs an offset query using GraphQL filters and projection. */
    public QueryResult findOffset(final TransactionFilterInput filter, final List<String> requestedColumns,
                                  final String sortColumn, final String sortDirection, final int limit,
                                  final long offset) {
        final List<String> columns = projection(requestedColumns, sortColumn);
        final MapSqlParameterSource parameters = filters(filter)
                .addValue("queryLimit", limit)
                .addValue("offset", offset);
        final List<String> predicates = filterPredicates(filter);
        final String sql = "SELECT " + String.join(", ", columns) + " FROM order_transactions WHERE "
                + (predicates.isEmpty() ? "TRUE" : String.join(" AND ", predicates))
                + " ORDER BY " + sortColumn + " " + sortDirection + secondaryOrder(sortColumn, sortDirection)
                + " LIMIT :queryLimit OFFSET :offset";
        return query(sql, parameters, columns);
    }

    /** Counts rows matching rich GraphQL filters. */
    public long count(final TransactionFilterInput filter) {
        final List<String> predicates = filterPredicates(filter);
        final String sql = "SELECT COUNT(*) FROM order_transactions WHERE "
                + (predicates.isEmpty() ? "TRUE" : String.join(" AND ", predicates));
        return jdbcTemplate.queryForObject(sql, filters(filter), Long.class);
    }

    /** Runs a compact PostgreSQL EXPLAIN ANALYZE. */
    public List<String> explain(final String sql, final java.util.Map<String, ?> parameters) {
        return jdbcTemplate.queryForList("EXPLAIN (ANALYZE, BUFFERS) " + sql, parameters).stream()
                .map(row -> String.valueOf(row.values().iterator().next()).trim())
                .limit(8)
                .toList();
    }

    private QueryResult query(final String sql, final MapSqlParameterSource parameters,
                              final List<String> selectedColumns) {
        final long startedAt = System.nanoTime();
        final List<TransactionDto> rows = jdbcTemplate.query(sql, parameters, this::mapRow);
        return new QueryResult(sql, parameters.getValues(), rows, selectedColumns,
                (System.nanoTime() - startedAt) / 1_000_000);
    }

    private void addBoundary(final List<String> predicates, final MapSqlParameterSource parameters,
                             final GraphqlCursorPayload cursor, final String sortColumn, final String sortField,
                             final String sortDirection, final boolean before) {
        if (cursor == null) {
            return;
        }
        if (!cursor.sortField().equals(sortField) || !cursor.sortDirection().equals(sortDirection)) {
            throw new IllegalArgumentException("Cursor was created for a different sort order");
        }
        final boolean greater = "ASC".equals(sortDirection) != before;
        final String operator = greater ? ">" : "<";
        final String prefix = before ? "before" : "after";
        parameters.addValue(prefix + "Value", cursorValue(sortField, cursor.sortValue()));
        parameters.addValue(prefix + "Id", cursor.id());
        if ("id".equals(sortColumn)) {
            predicates.add("id " + operator + " :" + prefix + "Id");
        } else {
            predicates.add("(" + sortColumn + ", id) " + operator + " (:" + prefix + "Value, :" + prefix + "Id)");
        }
    }

    private MapSqlParameterSource filters(final TransactionFilterInput filter) {
        final TransactionFilterInput value = filter == null ? new TransactionFilterInput(
                null, List.of(), List.of(), null, null, null, null) : filter;
        return new MapSqlParameterSource()
                .addValue("keyword", value.keyword() == null || value.keyword().isBlank()
                        ? null : "%" + value.keyword().trim() + "%")
                .addValue("categories", value.categories())
                .addValue("statuses", value.statuses())
                .addValue("minAmount", value.minAmount())
                .addValue("maxAmount", value.maxAmount())
                .addValue("createdAfter", toTimestamp(value.createdAfter()))
                .addValue("createdBefore", toTimestamp(value.createdBefore()));
    }

    private List<String> filterPredicates(final TransactionFilterInput filter) {
        final List<String> predicates = new ArrayList<>();
        if (filter == null) {
            return predicates;
        }
        if (filter.keyword() != null && !filter.keyword().isBlank()) {
            predicates.add("(customer_email ILIKE :keyword OR description ILIKE :keyword)");
        }
        if (filter.categories() != null && !filter.categories().isEmpty()) {
            predicates.add("category IN (:categories)");
        }
        if (filter.statuses() != null && !filter.statuses().isEmpty()) {
            predicates.add("status IN (:statuses)");
        }
        if (filter.minAmount() != null) {
            predicates.add("amount >= :minAmount");
        }
        if (filter.maxAmount() != null) {
            predicates.add("amount <= :maxAmount");
        }
        if (filter.createdAfter() != null) {
            predicates.add("created_at >= :createdAfter");
        }
        if (filter.createdBefore() != null) {
            predicates.add("created_at <= :createdBefore");
        }
        if (filter.minAmount() != null && filter.maxAmount() != null
                && filter.minAmount().compareTo(filter.maxAmount()) > 0) {
            throw new IllegalArgumentException("minAmount must not exceed maxAmount");
        }
        if (filter.createdAfter() != null && filter.createdBefore() != null
                && filter.createdAfter().isAfter(filter.createdBefore())) {
            throw new IllegalArgumentException("createdAfter must not be after createdBefore");
        }
        return predicates;
    }

    private List<String> projection(final List<String> requestedColumns, final String sortColumn) {
        final Set<String> allowed = Set.of("id", "public_id", "customer_email", "category", "status", "amount",
                "description", "created_at");
        final Set<String> unique = new HashSet<>(requestedColumns);
        unique.add("id");
        unique.add(sortColumn);
        return allowed.stream().filter(unique::contains).toList();
    }

    private String secondaryOrder(final String sortColumn, final String direction) {
        return "id".equals(sortColumn) ? "" : ", id " + direction;
    }

    private String opposite(final String direction) {
        return "ASC".equals(direction) ? "DESC" : "ASC";
    }

    private Object cursorValue(final String sortField, final String value) {
        return switch (sortField) {
            case "ID" -> Long.valueOf(value);
            case "AMOUNT" -> new BigDecimal(value);
            case "CREATED_AT" -> Timestamp.from(Instant.parse(value));
            case "CUSTOMER_EMAIL" -> value;
            default -> throw new IllegalArgumentException("Unsupported cursor sort field");
        };
    }

    private Timestamp toTimestamp(final Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private TransactionDto mapRow(final ResultSet resultSet, final int rowNumber) throws SQLException {
        final Set<String> columns = new HashSet<>();
        final ResultSetMetaData metadata = resultSet.getMetaData();
        for (int index = 1; index <= metadata.getColumnCount(); index++) {
            columns.add(metadata.getColumnLabel(index));
        }
        return new TransactionDto(
                columns.contains("id") ? resultSet.getLong("id") : null,
                columns.contains("public_id") ? resultSet.getObject("public_id", UUID.class) : null,
                columns.contains("customer_email") ? resultSet.getString("customer_email") : null,
                columns.contains("category") ? resultSet.getString("category") : null,
                columns.contains("status") ? resultSet.getString("status") : null,
                columns.contains("amount") ? resultSet.getBigDecimal("amount") : null,
                columns.contains("description") ? resultSet.getString("description") : null,
                columns.contains("created_at") ? createdAt(resultSet) : null);
    }

    private Instant createdAt(final ResultSet resultSet) throws SQLException {
        return resultSet.getObject("created_at", OffsetDateTime.class).toInstant();
    }

    /** Captures generated SQL, parameters, projected rows, and database duration. */
    public record QueryResult(String sql, java.util.Map<String, Object> parameters, List<TransactionDto> rows,
                              List<String> selectedColumns, long databaseTimeMs) {
    }
}
