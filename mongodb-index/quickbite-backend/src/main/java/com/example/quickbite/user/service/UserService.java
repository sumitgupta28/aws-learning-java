package com.example.quickbite.user.service;

import com.example.quickbite.exception.DuplicateEmailException;
import com.example.quickbite.exception.NotFoundException;
import com.example.quickbite.user.domain.User;
import com.example.quickbite.user.dto.UserResponse;
import com.example.quickbite.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/** User registration and email-based login. */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository repository;
    private final Clock clock;

    /**
     * Registers a new user.
     *
     * @param email the email, unique per user
     * @param name  the display name
     * @return the created user
     * @throws DuplicateEmailException when the email is already registered
     */
    public UserResponse register(final String email, final String name) {
        final String normalized = email.trim().toLowerCase();
        if (repository.findByEmail(normalized).isPresent()) {
            throw new DuplicateEmailException(normalized);
        }
        try {
            final User saved = repository.save(User.builder()
                    .email(normalized).name(name.trim()).createdAt(Instant.now(clock)).build());
            log.info("Registered user {}", saved.getId());
            return toResponse(saved);
        } catch (DuplicateKeyException e) {
            throw new DuplicateEmailException(normalized);
        }
    }

    /**
     * Looks a user up by email.
     *
     * @param email the email
     * @return the user
     * @throws NotFoundException when no user has that email
     */
    public UserResponse login(final String email) {
        final User user = repository.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() -> new NotFoundException("No user with email '" + email + "'"));
        log.info("User {} logged in", user.getId());
        return toResponse(user);
    }

    private UserResponse toResponse(final User u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getName(), u.getCreatedAt());
    }
}
