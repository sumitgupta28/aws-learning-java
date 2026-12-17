package com.sumitdev.login.auth.dto;

import com.sumitdev.login.auth.validation.IsoCountryCode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Registration API request. */
@Schema(description = "Credentials used to register a user")
public record RegisterRequest(
        @NotBlank @Email @Size(max = 320)
        @Schema(description = "User email address", example = "learner@example.com")
        String email,
        @NotBlank @Size(min = 12, max = 72)
        @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).+$",
                message = "must contain upper, lower, numeric, and symbol characters")
        @Schema(description = "Password with at least 12 characters and mixed character classes")
        String password,
        @NotBlank @IsoCountryCode
        @Schema(description = "ISO 3166-1 alpha-2 country code", example = "US")
        String regionCode
) {
    /** Creates a registration request with a canonical country code. */
    public RegisterRequest {
        regionCode = regionCode == null ? null : regionCode.trim().toUpperCase(java.util.Locale.ROOT);
    }
}
