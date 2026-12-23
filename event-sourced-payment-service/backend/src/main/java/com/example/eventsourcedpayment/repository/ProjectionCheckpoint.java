package com.example.eventsourcedpayment.repository;

import java.time.Instant;

/**
 * Current projection progress.
 *
 * @param projectorName projector identifier
 * @param lastGlobalPosition last fully projected event position
 * @param updatedAt checkpoint update time
 */
public record ProjectionCheckpoint(
        String projectorName,
        long lastGlobalPosition,
        Instant updatedAt
) {
}
