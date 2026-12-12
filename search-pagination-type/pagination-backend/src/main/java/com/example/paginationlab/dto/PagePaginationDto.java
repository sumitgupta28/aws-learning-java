package com.example.paginationlab.dto;

/** Page-based navigation metadata. */
public record PagePaginationDto(
        int currentPage, int pageSize, int totalPages, long totalElements, boolean isFirst, boolean isLast
) {
}
