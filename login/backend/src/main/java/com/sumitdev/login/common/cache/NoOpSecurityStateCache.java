package com.sumitdev.login.common.cache;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/** Cache implementation that deliberately discards all values. */
@Component
@ConditionalOnProperty(name = "app.cache.mode", havingValue = "noop")
public class NoOpSecurityStateCache implements SecurityStateCache {

    @Override
    public Optional<UserSecurityState> findUserByEmail(String email) {
        return Optional.empty();
    }

    @Override
    public Optional<UserSecurityState> findUserById(UUID userId) {
        return Optional.empty();
    }

    @Override
    public void putUser(UserSecurityState state) {
        // Intentionally empty.
    }

    @Override
    public Optional<String> findJwksPayload() {
        return Optional.empty();
    }

    @Override
    public void putJwksPayload(String payload) {
        // Intentionally empty.
    }
}
