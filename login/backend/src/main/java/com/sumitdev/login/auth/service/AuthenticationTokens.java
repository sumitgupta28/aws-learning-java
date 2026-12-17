package com.sumitdev.login.auth.service;

/** Internal result containing an access token and the opaque refresh token. */
public record AuthenticationTokens(String accessToken, String refreshToken) {
}
