package com.sumitdev.login.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Persisted opaque refresh-token state and token-family metadata. */
@Entity
@Table(name = "refresh_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {
    @Id
    private UUID id;

    @Column(name = "family_id", nullable = false)
    private UUID familyId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "replaced_by_id")
    private UUID replacedById;

    private RefreshToken(UUID id, UUID familyId, UUID userId, String tokenHash, Instant createdAt, Instant expiresAt) {
        this.id = id;
        this.familyId = familyId;
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    /**
     * Creates a refresh token in an existing or newly created family.
     *
     * @param id UUIDv7 token identifier
     * @param familyId UUIDv7 token-family identifier
     * @param userId owning user identifier
     * @param tokenHash SHA-256 token digest
     * @param createdAt creation timestamp
     * @param expiresAt expiration timestamp
     * @return a new transient refresh token
     */
    public static RefreshToken create(UUID id, UUID familyId, UUID userId, String tokenHash,
                                      Instant createdAt, Instant expiresAt) {
        return new RefreshToken(id, familyId, userId, tokenHash, createdAt, expiresAt);
    }

    /**
     * Marks this token as rotated to its replacement.
     *
     * @param replacementId replacement token identifier
     * @param at rotation timestamp
     */
    public void rotate(UUID replacementId, Instant at) {
        this.replacedById = replacementId;
        this.revokedAt = at;
    }

    /**
     * Revokes this token if it has not already been revoked.
     *
     * @param at revocation timestamp
     */
    public void revoke(Instant at) {
        if (revokedAt == null) {
            revokedAt = at;
        }
    }

    /**
     * Reports whether this token can be used.
     *
     * @param now current timestamp
     * @return true when unrevoked and unexpired
     */
    public boolean isActive(Instant now) {
        return revokedAt == null && replacedById == null && expiresAt.isAfter(now);
    }
}
