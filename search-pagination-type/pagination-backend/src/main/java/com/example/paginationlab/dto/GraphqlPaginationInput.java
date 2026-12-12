package com.example.paginationlab.dto;

/** Flexible strategy input for the GraphQL search query. */
public record GraphqlPaginationInput(
        String strategy,
        Integer limit,
        Integer first,
        Integer offset,
        String after,
        String sinceId,
        String before
) {
}
