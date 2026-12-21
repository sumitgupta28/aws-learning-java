package com.example.filterdemo.fintech.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** Request to ban a merchant, a card number, or both. */
@Schema(description = "At least one merchant ID or card number must be supplied")
public record BlockRequest(
        @Schema(description = "Merchant identifier to ban", nullable = true, example = "merchant-fraud-1")
        @Size(max = 200) String merchantId,
        @Schema(description = "Luhn-valid card number to ban", nullable = true, example = "5555555555554444")
        @Size(max = 23) String cardNumber) {
}
