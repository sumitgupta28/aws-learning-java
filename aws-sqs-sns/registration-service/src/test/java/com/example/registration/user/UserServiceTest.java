package com.example.registration.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.registration.event.UserEventPublisher;
import com.example.registration.event.UserRegisteredEvent;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

class UserServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    private UserRepository repository;
    private PasswordEncoder passwordEncoder;
    private UserEventPublisher publisher;
    private UserService service;

    @BeforeEach
    void setUp() {
        repository = mock(UserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        publisher = mock(UserEventPublisher.class);
        service = new UserService(repository, passwordEncoder, publisher, Clock.fixed(NOW, ZoneOffset.UTC));
        when(passwordEncoder.encode("s3cretPass")).thenReturn("bcrypt-hash");
    }

    @Test
    void registersPendingUserWithHashedPasswordAndPublishesEvent() {
        RegisterUserResponse response = service.register(
                new RegisterUserRequest("  Ada Lovelace ", " Ada@Example.COM ", "s3cretPass"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(repository).saveAndFlush(saved.capture());
        User user = saved.getValue();
        assertThat(user.getEmail()).isEqualTo("ada@example.com");
        assertThat(user.getFullName()).isEqualTo("Ada Lovelace");
        assertThat(user.getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
        assertThat(user.getCreatedAt()).isEqualTo(NOW);
        assertThat(user.getUpdatedAt()).isEqualTo(NOW);

        ArgumentCaptor<UserRegisteredEvent> event = ArgumentCaptor.forClass(UserRegisteredEvent.class);
        verify(publisher).publish(event.capture());
        assertThat(event.getValue().userId()).isEqualTo(user.getId());
        assertThat(event.getValue().email()).isEqualTo("ada@example.com");
        assertThat(event.getValue().fullName()).isEqualTo("Ada Lovelace");
        assertThat(event.getValue().timestamp()).isEqualTo(NOW);
        assertThat(event.getValue().eventId()).isNotNull();

        assertThat(response.userId()).isEqualTo(user.getId());
        assertThat(response.status()).isEqualTo(UserStatus.PENDING_VERIFICATION);
    }

    @Test
    void rejectsKnownEmailWithoutSavingOrPublishing() {
        when(repository.existsByEmail("ada@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterUserRequest("Ada", "ada@example.com", "s3cretPass")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);

        verify(repository, never()).saveAndFlush(any());
        verify(publisher, never()).publish(any());
    }

    @Test
    void uniqueConstraintRaceIsReportedAsDuplicate() {
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("users_email_key"));

        assertThatThrownBy(() -> service.register(new RegisterUserRequest("Ada", "ada@example.com", "s3cretPass")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);

        verify(publisher, never()).publish(any());
    }
}
