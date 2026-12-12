package com.example.paginationlab.dto;

import java.time.Instant;

/** Time-window navigation metadata. */
public record TimePaginationDto(
        Instant windowStart,
        Instant windowEnd,
        Instant nextBeforeTimestamp,
        Long nextTieBreakerId,
        boolean hasMore
) {
}
