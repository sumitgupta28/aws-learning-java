package com.example.quickbite.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Login payload (email-based lookup).
 *
 * @param email the email address
 */
@Schema(description = "Login request")
public record LoginRequest(@Schema(example = "alice@example.com") @NotBlank @Email String email) {
}
