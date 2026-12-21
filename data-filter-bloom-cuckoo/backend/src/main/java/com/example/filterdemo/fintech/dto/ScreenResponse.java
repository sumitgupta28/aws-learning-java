package com.example.filterdemo.fintech.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Authorization result for a merchant and card number. */
@Schema(description = "Fintech authorization outcome")
public record ScreenResponse(
        @Schema(description = "Whether the transaction is authorized") boolean authorized,
        @Schema(description = "Reason for the authorization decision", example = "AUTHORIZED") String reason) {
}
