package com.example.eventsourcedpayment.dto;

import com.example.eventsourcedpayment.repository.ProjectionCheckpoint;

import java.time.Instant;

/**
 * Projection progress response.
 *
 * @param projectorName projector identifier
 * @param lastGlobalPosition last projected event position
 * @param latestGlobalPosition latest event-store position
 * @param lag unprojected event count
 * @param updatedAt checkpoint time
 */
public record ProjectionCheckpointResponse(
        String projectorName,
        long lastGlobalPosition,
        long latestGlobalPosition,
        long lag,
        Instant updatedAt
) {

    /**
     * Maps checkpoint progress.
     *
     * @param checkpoint checkpoint row
     * @param latestGlobalPosition latest event position
     * @return response DTO
     */
    public static ProjectionCheckpointResponse from(
            ProjectionCheckpoint checkpoint,
            long latestGlobalPosition) {
        return new ProjectionCheckpointResponse(
                checkpoint.projectorName(),
                checkpoint.lastGlobalPosition(),
                latestGlobalPosition,
                Math.max(0, latestGlobalPosition - checkpoint.lastGlobalPosition()),
                checkpoint.updatedAt());
    }
}
