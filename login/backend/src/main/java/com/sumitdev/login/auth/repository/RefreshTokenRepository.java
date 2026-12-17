package com.sumitdev.login.auth.repository;

import com.sumitdev.login.auth.domain.RefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence operations for rotating refresh-token families. */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    /**
     * Finds a token's family before taking deterministic family-wide locks.
     *
     * @param tokenHash SHA-256 digest of the opaque token
     * @return the token-family identifier, when present
     */
    @Query("select token.familyId from RefreshToken token where token.tokenHash = :tokenHash")
    Optional<UUID> findFamilyIdByTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * Loads and locks every token in a family in deterministic identifier order.
     *
     * @param familyId refresh-token family identifier
     * @return all tokens in the family
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select token from RefreshToken token where token.familyId = :familyId order by token.id")
    List<RefreshToken> findAllByFamilyIdForUpdate(@Param("familyId") UUID familyId);
}
