package com.example.redissentinel.user.dto;

import com.example.redissentinel.user.domain.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public final class UserDtos {
    private UserDtos() {
    }

    public record CreateUserRequest(
            @NotBlank(message = "name is required") String name,
            @NotBlank(message = "email is required") @Email(message = "email must be valid") String email) {
    }

    public record UpdateUserRequest(
            @NotBlank(message = "name is required") String name,
            @NotBlank(message = "email is required") @Email(message = "email must be valid") String email) {
    }

    public record UserResponse(Long id, String name, String email, boolean cached) {
        public static UserResponse from(User user, boolean cached) {
            return new UserResponse(user.getId(), user.getName(), user.getEmail(), cached);
        }
    }
}
