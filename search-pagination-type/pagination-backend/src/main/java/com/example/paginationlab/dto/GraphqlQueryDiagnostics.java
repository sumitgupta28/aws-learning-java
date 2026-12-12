package com.example.paginationlab.dto;

import java.util.List;

/** GraphQL resolver and database diagnostics for one connection query. */
public record GraphqlQueryDiagnostics(
        long executionTimeMs,
        long resolverTimeMs,
        long databaseTimeMs,
        String queryStrategy,
        int requestedFieldCount,
        List<String> selectedColumns,
        String generatedSqlHint,
        List<String> explainAnalyze,
        boolean countQueryExecuted
) {
}
