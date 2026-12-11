package com.example.sharding.migration;

import java.time.Instant;

/**
 * In-memory status of the most recent backfill.
 *
 * @param rowsTotal   expected number of rows across the primary shards at backfill start
 * @param rowsScanned number of primary rows inspected
 * @param rowsMoved   rows inserted onto their target owner
 * @param status      IDLE, RUNNING, COMPLETED or FAILED
 * @param error       failure message, if the last run failed
 * @param startedAt   time the last run started
 * @param finishedAt  time the last run finished
 */
public record MigrationProgress(
        long rowsTotal,
        long rowsScanned,
        long rowsMoved,
        String status,
        String error,
        Instant startedAt,
        Instant finishedAt) {

    /**
     * Creates the initial empty migration state.
     *
     * @return idle status
     */
    public static MigrationProgress idle() {
        return new MigrationProgress(0, 0, 0, "IDLE", null, null, null);
    }
}
