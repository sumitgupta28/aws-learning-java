package com.example.filterdemo.fintech.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Result of adding merchant and card-hash bans. */
@Schema(description = "Block-list insertion result")
public record BlockResponse(
        @Schema(description = "Normalized merchant identifier", nullable = true) String merchantId,
        @Schema(description = "Normalized card hash", nullable = true) String cardHash,
        @Schema(description = "Whether at least one new item was added") boolean added) {
}
