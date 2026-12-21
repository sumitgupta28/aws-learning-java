package com.example.filterdemo.fintech.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Result of removing merchant and card-number bans. */
@Schema(description = "Block-list removal result")
public record RemovalResponse(
        @Schema(description = "Normalized merchant identifier", nullable = true) String merchantId,
        @Schema(description = "Normalized card number", nullable = true) String cardNumber,
        @Schema(description = "Whether at least one active item was removed") boolean removed) {
}
