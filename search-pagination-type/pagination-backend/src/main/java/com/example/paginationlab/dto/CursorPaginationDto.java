package com.example.paginationlab.dto;

/** Cursor-based navigation metadata. */
public record CursorPaginationDto(
        String nextCursor, String prevCursor, boolean hasNext, boolean hasPrevious, int limit
) {
}
