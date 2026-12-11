package com.example.sharding.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Profile response with routing metadata.
 *
 * @param userId        stable profile key
 * @param username      display name
 * @param email         email address
 * @param servedByShard PostgreSQL shard that served the primary operation
 * @param hashValue     exact signed 64-bit SHA-256 prefix used for ring lookup
 * @param latencyMs     elapsed operation time in milliseconds
 */
@Schema(description = "User profile and shard-routing metadata")
public record UserProfileResponse(
        String userId,
        String username,
        String email,
        String servedByShard,
        String hashValue,
        long latencyMs) {
}
