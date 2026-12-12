package com.example.paginationlab.dto;

/** Offset-based navigation metadata. */
public record OffsetPaginationDto(long offset, int limit, long totalElements, boolean hasNext, boolean hasPrevious) {
}
