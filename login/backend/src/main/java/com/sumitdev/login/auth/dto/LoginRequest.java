package com.sumitdev.login.auth.dto;

import com.sumitdev.login.auth.validation.IsoCountryCode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Login API request. */
@Schema(description = "User login credentials")
public record LoginRequest(
        @NotBlank @Email @Size(max = 320)
        @Schema(description = "User email address", example = "learner@example.com")
        String email,
        @NotBlank @Size(max = 72)
        @Schema(description = "User password")
        String password,
        @NotBlank @IsoCountryCode
        @Schema(description = "ISO 3166-1 alpha-2 country code selected by the client", example = "US")
        String regionCode
) {
    /** Creates a login request with a canonical country code. */
    public LoginRequest {
        regionCode = regionCode == null ? null : regionCode.trim().toUpperCase(java.util.Locale.ROOT);
    }
}
