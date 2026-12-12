package com.example.paginationlab.dto;

/** Keyset navigation metadata. */
public record KeysetPaginationDto(Long lastSeenId, Long firstSeenId, boolean hasMore, int limit) {
}
