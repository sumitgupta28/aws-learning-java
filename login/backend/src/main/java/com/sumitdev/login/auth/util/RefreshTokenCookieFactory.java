package com.sumitdev.login.auth.util;

import com.sumitdev.login.auth.config.AuthProperties;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** Builds secure refresh-token cookies and matching expiry cookies. */
@Component
public class RefreshTokenCookieFactory {
    private static final String COOKIE_PATH = "/api/v1/auth";

    private final AuthProperties properties;

    /**
     * Creates the cookie factory.
     *
     * @param properties authentication settings
     */
    public RefreshTokenCookieFactory(AuthProperties properties) {
        this.properties = properties;
    }

    /**
     * Builds a secure refresh cookie.
     *
     * @param token opaque refresh-token value
     * @return response cookie
     */
    public ResponseCookie create(String token) {
        return base(token).maxAge(properties.refreshTokenTtl()).build();
    }

    /**
     * Builds a cookie that removes the refresh token.
     *
     * @return zero-max-age response cookie
     */
    public ResponseCookie clear() {
        return base("").maxAge(0).build();
    }

    /**
     * Returns the configured cookie name.
     *
     * @return cookie name
     */
    public String cookieName() {
        return properties.refreshCookieName();
    }

    private ResponseCookie.ResponseCookieBuilder base(String token) {
        return ResponseCookie.from(properties.refreshCookieName(), token)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path(COOKIE_PATH);
    }
}
