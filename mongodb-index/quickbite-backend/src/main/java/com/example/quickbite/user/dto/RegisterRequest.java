package com.example.quickbite.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Registration payload.
 *
 * @param email the email address
 * @param name  the display name
 */
@Schema(description = "Registration request")
public record RegisterRequest(
        @Schema(example = "alice@example.com") @NotBlank @Email String email,
        @Schema(example = "Alice") @NotBlank String name) {
}
