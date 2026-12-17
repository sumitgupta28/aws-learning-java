package com.sumitdev.login.auth.service;

import com.sumitdev.login.auth.config.AuthProperties;
import com.sumitdev.login.auth.config.JwtKeyPair;
import com.sumitdev.login.auth.config.JwtKeyConfiguration;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/** Issues and verifies RSA-signed access tokens. */
@Service
public class JwtService {
    private final JwtKeyPair keyPair;
    private final AuthProperties properties;
    private final Clock clock;

    /**
     * Creates the JWT service with shared signing-key material.
     *
     * @param properties authentication settings
     * @param clock application clock
     * @param keyPair RSA signing-key pair
     */
    @Autowired
    public JwtService(AuthProperties properties, Clock clock, JwtKeyPair keyPair) {
        this.keyPair = keyPair;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Creates an isolated JWT service using generated in-process RSA key material.
     *
     * @param properties authentication settings
     * @param clock application clock
     */
    public JwtService(AuthProperties properties, Clock clock) {
        this(properties, clock, new JwtKeyConfiguration().jwtKeyPair(properties));
    }

    /**
     * Issues a 15-minute access token for a user.
     *
     * @param userId authenticated user identifier
     * @param regionCode validated request-region context in ISO 3166-1 alpha-2 form
     * @return compact signed JWT
     */
    public String issue(UUID userId, String regionCode) {
        Instant now = clock.instant();
        return Jwts.builder()
                .issuer(properties.issuer())
                .subject(userId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.accessTokenTtl())))
                .claim("type", "access")
                .claim("region", regionCode)
                .header().keyId(keyPair.keyId()).and()
                .signWith(keyPair.privateKey(), Jwts.SIG.RS256)
                .compact();
    }

    /**
     * Validates a token and extracts the authenticated user identifier.
     *
     * @param token compact JWT
     * @return user identifier contained in a valid access token
     */
    public UUID parseUserId(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(keyPair.publicKey())
                .requireIssuer(properties.issuer())
                .clock(() -> Date.from(clock.instant()))
                .build()
                .parseSignedClaims(token)
                .getPayload();
        if (!"access".equals(claims.get("type", String.class))) {
            throw new IllegalArgumentException("Not an access token");
        }
        String regionCode = claims.get("region", String.class);
        if (regionCode == null || regionCode.length() != 2) {
            throw new IllegalArgumentException("Access token has no valid region claim");
        }
        return UUID.fromString(claims.getSubject());
    }

    /**
     * Returns configured access-token lifetime in seconds.
     *
     * @return token lifetime in seconds
     */
    public long accessTokenTtlSeconds() {
        return properties.accessTokenTtl().toSeconds();
    }
}
