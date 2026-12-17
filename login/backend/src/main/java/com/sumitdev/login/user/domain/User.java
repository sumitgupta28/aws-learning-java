package com.sumitdev.login.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Persisted user identity and credential state. */
@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {
    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 320)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "region_code", nullable = false, length = 2)
    private String regionCode;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    private User(UUID id, String email, String passwordHash, String regionCode, Instant now) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.regionCode = regionCode;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * Creates a new user in the canonicalized email form.
     *
     * @param id generated UUIDv7 identifier
     * @param email normalized email address
     * @param passwordHash Argon2 password hash
     * @param regionCode registration-time home country
     * @param now creation timestamp
     * @return a new transient user
     */
    public static User create(UUID id, String email, String passwordHash, String regionCode, Instant now) {
        return new User(id, email, passwordHash, regionCode, now);
    }
}
