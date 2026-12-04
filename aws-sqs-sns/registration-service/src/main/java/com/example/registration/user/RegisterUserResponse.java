package com.example.registration.user;

import java.util.UUID;

public record RegisterUserResponse(UUID userId, String email, UserStatus status) {

    static RegisterUserResponse from(User user) {
        return new RegisterUserResponse(user.getId(), user.getEmail(), user.getStatus());
    }
}
