package com.sumitdev.login.user.service;

import com.sumitdev.login.user.domain.User;
import com.sumitdev.login.user.exception.UserNotFoundException;
import com.sumitdev.login.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserServiceTest {
    @Test
    void mapsAuthenticatedUserToSafeProfile() {
        UserRepository repository = mock(UserRepository.class);
        UUID userId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-01-01T00:00:00Z");
        when(repository.findById(userId)).thenReturn(Optional.of(
                User.create(userId, "person@example.com", "never-expose", "US", createdAt)));
        UserService service = new UserService(repository);

        assertThat(service.findProfile(userId))
                .satisfies(profile -> {
                    assertThat(profile.id()).isEqualTo(userId);
                    assertThat(profile.email()).isEqualTo("person@example.com");
                    assertThat(profile.regionCode()).isEqualTo("US");
                    assertThat(profile.createdAt()).isEqualTo(createdAt);
                });
    }

    @Test
    void rejectsMissingAuthenticatedUser() {
        UserRepository repository = mock(UserRepository.class);
        UUID userId = UUID.randomUUID();
        when(repository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new UserService(repository).findProfile(userId))
                .isInstanceOf(UserNotFoundException.class);
    }
}
