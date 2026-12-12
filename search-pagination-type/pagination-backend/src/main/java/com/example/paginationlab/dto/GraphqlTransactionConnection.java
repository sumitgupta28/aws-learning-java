package com.example.paginationlab.dto;

import java.util.List;

/** Relay-style transaction connection returned from GraphQL. */
public record GraphqlTransactionConnection(
        List<GraphqlTransactionEdge> edges,
        GraphqlPageInfo pageInfo,
        Long totalCount,
        GraphqlQueryDiagnostics diagnostics
) {
}
