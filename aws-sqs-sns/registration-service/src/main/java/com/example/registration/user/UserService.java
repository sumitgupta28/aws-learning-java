package com.example.registration.user;

import com.example.registration.event.UserEventPublisher;
import com.example.registration.event.UserRegisteredEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserEventPublisher eventPublisher;
    private final Clock clock;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       UserEventPublisher eventPublisher, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Saves the user, then publishes {@link UserRegisteredEvent} inside the same transaction: if SQS rejects the
     * message the insert rolls back. The row is flushed first so a unique-email race fails before anything is sent.
     */
    @Transactional
    public RegisterUserResponse register(RegisterUserRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException(email);
        }

        Instant now = clock.instant();
        User user = User.builder()
                .id(UUID.randomUUID())
                .fullName(request.fullName().trim())
                .email(email)
                .passwordHash(passwordEncoder.encode(request.password()))
                .status(UserStatus.PENDING_VERIFICATION)
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Concurrent registration with the same email won the unique constraint.
            throw new EmailAlreadyRegisteredException(email);
        }

        eventPublisher.publish(new UserRegisteredEvent(
                UUID.randomUUID(), user.getId(), user.getEmail(), user.getFullName(), now));
        log.info("Registered user {} ({})", user.getId(), user.getEmail());
        return RegisterUserResponse.from(user);
    }
}
