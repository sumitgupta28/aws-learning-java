package com.sumitdev.login.auth.exception;

/** Indicates an absent, expired, revoked, or reused refresh token. */
public class RefreshTokenException extends RuntimeException {

    /**
     * Creates a refresh-token exception.
     *
     * @param message safe client-facing detail
     */
    public RefreshTokenException(String message) {
        super(message);
    }
}
