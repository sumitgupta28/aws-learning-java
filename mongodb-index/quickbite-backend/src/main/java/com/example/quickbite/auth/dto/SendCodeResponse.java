package com.example.quickbite.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * Result of generating a code. The code is returned because email delivery is simulated.
 *
 * @param email      the email
 * @param code       the six-digit code
 * @param createdAt  creation time
 * @param expiresAt  time after which the code is invalid
 * @param ttlSeconds lifetime in seconds
 */
@Schema(description = "Generated one-time code (simulated delivery)")
public record SendCodeResponse(String email, String code, Instant createdAt, Instant expiresAt, long ttlSeconds) {
}
