package com.example.filterdemo.common;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/**
 * Read-only snapshot of one Redis key used to manage a filter.
 *
 * @param key        full Redis key name
 * @param structure  Redis structure holding the data
 * @param role       what the key is used for
 * @param properties filter parameters and statistics
 * @param entries    stored field/value pairs, empty for non-hash keys
 */
@Schema(description = "Read-only snapshot of a Redis key backing a filter")
public record RedisKeyView(
        @Schema(description = "Full Redis key name") String key,
        @Schema(description = "Redis structure holding the data") String structure,
        @Schema(description = "Purpose of the key") String role,
        @Schema(description = "Filter parameters and statistics") Map<String, String> properties,
        @Schema(description = "Stored field/value pairs") Map<String, String> entries) {
}
