package com.example.filterdemo.fintech.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request to screen a merchant and card number. */
@Schema(description = "Merchant and card to screen")
public record ScreenRequest(
        @Schema(description = "Merchant identifier", example = "merchant-123")
        @NotBlank @Size(max = 200) String merchantId,
        @Schema(description = "Luhn-valid payment card number", example = "4242424242424242")
        @NotBlank @Size(max = 23) String cardNumber) {
}
