package com.example.paginationlab.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Standard API response envelope shared by all pagination strategies.
 *
 * @param <T> result row type
 * @param <P> strategy-specific pagination metadata type
 */
@Schema(description = "Standard paginated API envelope")
public record PaginationResponse<T, P>(List<T> data, P pagination, DiagnosticsDto diagnostics) {
}
