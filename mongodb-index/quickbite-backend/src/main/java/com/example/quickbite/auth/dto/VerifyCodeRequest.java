package com.example.quickbite.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Request to verify a one-time code.
 *
 * @param email the email
 * @param code  the six-digit code
 */
@Schema(description = "Verify-code request")
public record VerifyCodeRequest(
        @NotBlank @Email String email,
        @Schema(example = "123456") @NotBlank @Pattern(regexp = "\\d{6}", message = "must be 6 digits") String code) {
}
