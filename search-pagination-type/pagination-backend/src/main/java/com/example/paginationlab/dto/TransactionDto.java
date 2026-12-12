package com.example.paginationlab.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Immutable transaction representation returned by the API.
 */
@Schema(description = "Order transaction returned by a pagination query")
public record TransactionDto(
        @Schema(example = "100001") Long id,
        @Schema(example = "d2719a37-63c1-4a47-89b9-37f1bc2c4da8") UUID publicId,
        @Schema(example = "customer123@example.com") String customerEmail,
        @Schema(example = "CLOUD") String category,
        @Schema(example = "COMPLETED") String status,
        @Schema(example = "199.99") BigDecimal amount,
        @Schema(example = "Cloud subscription order") String description,
        Instant createdAt
) {
}
