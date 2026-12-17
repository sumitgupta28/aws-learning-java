package com.sumitdev.login.user.repository;

import com.sumitdev.login.user.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Persistence operations for user identities. */
public interface UserRepository extends JpaRepository<User, UUID> {

    /**
     * Finds a user by canonical email address.
     *
     * @param email normalized email address
     * @return the matching user, when present
     */
    Optional<User> findByEmail(String email);

    /**
     * Tests whether a canonical email address exists.
     *
     * @param email normalized email address
     * @return true when the email is registered
     */
    boolean existsByEmail(String email);
}
