package com.example.eventsourcedpayment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Configures simulated downstream failures.
 *
 * @param enabled failure switch
 * @param failureCount number of failed deliveries, or {@code -1} until disabled
 */
public record SimulateOutboxFailureRequest(
        boolean enabled,
        @Schema(example = "2", description = "Use -1 to fail until disabled")
        Integer failureCount
) {
}
