package org.learning.bff.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Browser-safe authenticated profile.
 *
 * @param subject stable Okta subject
 * @param name display name
 * @param email email address
 */
public record UserProfile(
    @Schema(example = "00u123example") String subject,
    @Schema(example = "Asha Example") String name,
    @Schema(example = "asha@example.com") String email) {}
