package com.example.redissentinel.user.mapper;

import com.example.redissentinel.user.domain.User;
import com.example.redissentinel.user.dto.UserDtos;

public final class UserMapper {
    private UserMapper() {
    }

    public static UserDtos.UserResponse toResponse(User user, boolean cached) {
        return new UserDtos.UserResponse(user.getId(), user.getName(), user.getEmail(), cached);
    }
}
