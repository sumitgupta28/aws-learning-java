package com.sumitdev.login.auth.security;

import com.sumitdev.login.auth.config.AuthProperties;
import com.sumitdev.login.auth.config.JwtKeyConfiguration;
import com.sumitdev.login.auth.config.JwtKeyPair;
import com.sumitdev.login.auth.service.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-02-03T04:05:06Z"), ZoneOffset.UTC);

    @Test
    void issuesAndVerifiesRs256AccessTokenWithKeyId() {
        JwtKeyPair keyPair = keyPair("test-key-1");
        JwtService service = service(keyPair);
        UUID userId = UUID.randomUUID();

        String token = service.issue(userId, "CA");

        Jws<Claims> parsed = Jwts.parser().verifyWith(keyPair.publicKey())
                .clock(() -> Date.from(CLOCK.instant()))
                .build()
                .parseSignedClaims(token);
        assertThat(parsed.getHeader().getAlgorithm()).isEqualTo("RS256");
        assertThat(parsed.getHeader().getKeyId()).isEqualTo("test-key-1");
        assertThat(parsed.getPayload().get("region", String.class)).isEqualTo("CA");
        assertThat(service.parseUserId(token)).isEqualTo(userId);
        assertThat(service.accessTokenTtlSeconds()).isEqualTo(900);
    }

    @Test
    void rejectsTokenSignedWithDifferentPrivateKey() {
        JwtService issuingService = service(keyPair("issuer-key"));
        JwtService verifyingService = service(keyPair("verifier-key"));

        assertThatThrownBy(() -> verifyingService.parseUserId(issuingService.issue(UUID.randomUUID(), "US")))
                .isInstanceOf(JwtException.class);
    }

    private static JwtService service(JwtKeyPair keyPair) {
        return new JwtService(properties(keyPair.keyId()), CLOCK, keyPair);
    }

    private static JwtKeyPair keyPair(String keyId) {
        return new JwtKeyConfiguration().jwtKeyPair(properties(keyId));
    }

    private static AuthProperties properties(String keyId) {
        return new AuthProperties(null, null, keyId, Duration.ofMinutes(15), Duration.ofDays(7),
                "refresh_token", "test-issuer");
    }
}
