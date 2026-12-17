package com.sumitdev.login.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/** Safe public representation of an authenticated user. */
@Schema(description = "Authenticated user profile")
public record UserProfileResponse(
        UUID id,
        String email,
        String regionCode,
        Instant createdAt
) {
}
