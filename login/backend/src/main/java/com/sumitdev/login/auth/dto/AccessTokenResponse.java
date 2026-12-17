package com.sumitdev.login.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Access-token response; refresh tokens are delivered only through a secure cookie. */
@Schema(description = "Short-lived access token response")
public record AccessTokenResponse(
        @Schema(description = "Signed JWT access token") String accessToken,
        @Schema(description = "Authorization scheme") String tokenType,
        @Schema(description = "Seconds until access-token expiry") long expiresInSeconds
) {
}
