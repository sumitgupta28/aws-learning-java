package com.example.paginationlab.dto;

/** Authenticated sort-aware cursor payload used by GraphQL connections. */
public record GraphqlCursorPayload(String sortField, String sortDirection, String sortValue, Long id) {
}
