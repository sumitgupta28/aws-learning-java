package com.example.quickbite.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * User returned by the API.
 *
 * @param id        user id
 * @param email     email address
 * @param name      display name
 * @param createdAt creation time
 */
@Schema(description = "A QuickBite user")
public record UserResponse(String id, String email, String name, Instant createdAt) {
}
