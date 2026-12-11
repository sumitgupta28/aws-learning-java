package com.example.quickbite.auth.dto;

import com.example.quickbite.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Result of a successful verification.
 *
 * @param verified always true on success
 * @param message  human-readable message
 * @param user     the registered user for that email, or null if none exists
 */
@Schema(description = "Verification result")
public record VerifyCodeResponse(boolean verified, String message, UserResponse user) {
}
