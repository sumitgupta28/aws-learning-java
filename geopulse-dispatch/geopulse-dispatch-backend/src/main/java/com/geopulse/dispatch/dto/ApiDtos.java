package com.geopulse.dispatch.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;

/** API contracts for the GeoPulse index laboratory. */
public final class ApiDtos {
    private ApiDtos() {}

    @Schema(description = "Database index catalog entry")
    public record IndexDefinition(String indexName, String indexType, String tableName, String ddl,
                                  boolean enabled, long sizeBytes, String realWorldAnalogy,
                                  String targetQueryPreset) {}

    @Schema(description = "Explain query preset")
    public record ExplainRequest(
            @NotBlank(message = "preset is required") String preset,
            Map<String, Object> parameters) {}

    @Schema(description = "Structured execution telemetry")
    public record ExplainResponse(String preset, String sql, double planningTimeMs,
                                  double executionTimeMs, long sharedHitBlocks,
                                  long sharedReadBlocks, long heapFetches,
                                  List<String> scanTypes, Map<String, Object> plan,
                                  String rawExplainJson) {}

    @Schema(description = "Available query preset")
    public record QueryPreset(String id, String title, String description, String indexType) {}

    @Schema(description = "Result of a DDL lab operation")
    public record LabActionResponse(String action, String indexName, boolean success, String message) {}

    @Schema(description = "Radius search venue")
    public record VenueResponse(long id, String name, String category, String city,
                                double longitude, double latitude, double distanceMeters) {}
}
