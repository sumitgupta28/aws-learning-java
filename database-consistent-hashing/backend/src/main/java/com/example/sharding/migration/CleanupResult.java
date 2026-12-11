package com.example.sharding.migration;

/**
 * Result of deleting rows from shards that are no longer owners.
 *
 * @param rowsDeleted number of rows removed
 */
public record CleanupResult(long rowsDeleted) {
}
