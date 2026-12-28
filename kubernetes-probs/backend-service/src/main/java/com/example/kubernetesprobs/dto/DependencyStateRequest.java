package com.example.kubernetesprobs.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Request that changes the simulated dependency state.
 *
 * @param state either {@code UP} or {@code DOWN}
 */
public record DependencyStateRequest(
        @NotBlank(message = "state is required")
        @Pattern(regexp = "UP|DOWN", message = "state must be UP or DOWN")
        String state) {
}
