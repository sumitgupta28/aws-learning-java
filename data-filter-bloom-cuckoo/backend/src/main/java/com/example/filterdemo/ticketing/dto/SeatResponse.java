package com.example.filterdemo.ticketing.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** Snapshot of one seat's current state. */
@Schema(description = "Current seat state")
public record SeatResponse(
        @Schema(description = "Seat identifier", example = "A1") String seatId,
        @Schema(description = "Current reservation state") SeatStatus status,
        @Schema(description = "Remaining hold duration in seconds; zero when not held") long countdownSeconds,
        @Schema(description = "UTC time at which the hold began", nullable = true) Instant heldAt,
        @Schema(description = "UTC expiration time for a held seat", nullable = true) Instant expiresAt) {
}
