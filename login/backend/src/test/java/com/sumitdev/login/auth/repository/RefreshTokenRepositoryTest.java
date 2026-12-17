package com.sumitdev.login.auth.repository;

import com.sumitdev.login.auth.domain.RefreshToken;
import com.sumitdev.login.user.domain.User;
import com.sumitdev.login.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the Flyway-defined identity schema and token-family queries without Docker. */
@DataJpaTest
class RefreshTokenRepositoryTest {
    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Test
    void persistsAndLoadsTokensByDigestAndFamily() {
        Instant now = Instant.parse("2026-04-05T06:07:08Z");
        User user = userRepository.save(User.create(UUID.randomUUID(), "repo@example.com", "hash", "US", now));
        UUID familyId = UUID.randomUUID();
        RefreshToken token = refreshTokenRepository.save(RefreshToken.create(
                UUID.randomUUID(), familyId, user.getId(), "a".repeat(64), now, now.plusSeconds(900)));

        UUID loadedFamilyId = refreshTokenRepository.findFamilyIdByTokenHash("a".repeat(64)).orElseThrow();
        List<RefreshToken> family = refreshTokenRepository.findAllByFamilyIdForUpdate(familyId);

        assertThat(loadedFamilyId).isEqualTo(familyId);
        assertThat(family).extracting(RefreshToken::getId).containsExactly(token.getId());
    }
}
