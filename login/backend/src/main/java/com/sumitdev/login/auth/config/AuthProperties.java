package com.sumitdev.login.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Authentication settings supplied through Spring configuration. */
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        String jwtPrivateKey,
        String jwtPublicKey,
        String jwtKeyId,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        String refreshCookieName,
        String issuer
) {
}
