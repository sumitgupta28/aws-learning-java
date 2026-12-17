package com.sumitdev.login.common.cache;

import java.util.Optional;
import java.util.UUID;

/** Cache abstraction for authentication state and published JWKS payloads. */
public interface SecurityStateCache {

    /**
     * Finds cached security state by normalized email.
     *
     * @param email normalized email address
     * @return cached state when available
     */
    Optional<UserSecurityState> findUserByEmail(String email);

    /**
     * Finds cached security state by user identifier.
     *
     * @param userId user identifier
     * @return cached state when available
     */
    Optional<UserSecurityState> findUserById(UUID userId);

    /**
     * Stores user security state using the configured TTL.
     *
     * @param state user state to cache
     */
    void putUser(UserSecurityState state);

    /**
     * Reads the cached JWKS JSON payload.
     *
     * @return cached payload when available
     */
    Optional<String> findJwksPayload();

    /**
     * Stores a JWKS JSON payload using the configured TTL.
     *
     * @param payload JWKS JSON payload
     */
    void putJwksPayload(String payload);
}
