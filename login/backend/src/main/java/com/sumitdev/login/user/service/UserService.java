package com.sumitdev.login.user.service;

import com.sumitdev.login.user.dto.UserProfileResponse;
import com.sumitdev.login.user.exception.UserNotFoundException;
import com.sumitdev.login.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Provides authenticated-user profile operations. */
@Service
@Transactional(readOnly = true)
public class UserService {
    private final UserRepository userRepository;

    /**
     * Creates the user service.
     *
     * @param userRepository user persistence
     */
    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Reads the safe profile representation for the authenticated user.
     *
     * @param userId authenticated user identifier
     * @return public user profile
     */
    public UserProfileResponse findProfile(UUID userId) {
        return userRepository.findById(userId)
                .map(user -> new UserProfileResponse(user.getId(), user.getEmail(), user.getRegionCode(),
                        user.getCreatedAt()))
                .orElseThrow(UserNotFoundException::new);
    }
}
