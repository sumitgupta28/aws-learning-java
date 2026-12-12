package com.example.paginationlab.dto;

/** Relay connection page metadata. */
public record GraphqlPageInfo(
        boolean hasNextPage,
        boolean hasPreviousPage,
        String startCursor,
        String endCursor
) {
}
