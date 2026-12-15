package com.example.filterdemo.fintech.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** Request to ban a merchant, a card hash, or both. */
@Schema(description = "At least one merchant ID or card hash must be supplied")
public record BlockRequest(
        @Schema(description = "Merchant identifier to ban", nullable = true, example = "merchant-fraud-1")
        @Size(max = 200) String merchantId,
        @Schema(description = "Card hash to ban", nullable = true, example = "card-hash-fraud-1")
        @Size(max = 200) String cardHash) {
}
