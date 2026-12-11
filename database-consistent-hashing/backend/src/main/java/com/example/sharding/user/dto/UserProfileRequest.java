package com.example.sharding.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Profile create/update payload.
 *
 * @param userId   stable profile key used for shard routing
 * @param username display name
 * @param email    email address
 */
@Schema(description = "User profile to create or update")
public record UserProfileRequest(
        @Schema(example = "user_42") @NotBlank @Size(max = 64) String userId,
        @Schema(example = "Ada Lovelace") @NotBlank @Size(max = 100) String username,
        @Schema(example = "ada@example.com") @NotBlank @Email @Size(max = 150) String email) {
}
