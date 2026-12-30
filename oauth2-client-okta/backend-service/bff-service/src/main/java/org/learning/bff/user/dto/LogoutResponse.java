package org.learning.bff.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Successful BFF logout destination.
 *
 * @param redirectUri frontend destination
 */
public record LogoutResponse(@Schema(example = "http://localhost:5173") String redirectUri) {}
