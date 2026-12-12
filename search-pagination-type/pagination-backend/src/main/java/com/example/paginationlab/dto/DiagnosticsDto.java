package com.example.paginationlab.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Query observability details attached to every paginated response.
 */
@Schema(description = "Database and pagination diagnostics")
public record DiagnosticsDto(
        long executionTimeMs,
        String queryStrategy,
        String generatedSqlHint,
        boolean countQueryExecuted,
        @Schema(description = "Condensed PostgreSQL EXPLAIN ANALYZE plan lines") List<String> explainAnalyze
) {
}
