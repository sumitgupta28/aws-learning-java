package com.geopulse.dispatch.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.geopulse.dispatch.dto.ApiDtos;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Executes benchmark presets and converts PostgreSQL JSON plans into API telemetry. */
@Slf4j
@Service
public class ExplainService {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /** Creates the explain service. */
    public ExplainService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /** Lists benchmark query presets. */
    public List<ApiDtos.QueryPreset> presets() {
        return List.of(
                new ApiDtos.QueryPreset("time-range", "Time-range pagination", "Created-at B-Tree range and sorted paging", "B-TREE"),
                new ApiDtos.QueryPreset("tracking-equality", "Tracking code equality", "Strict tracking-code equality lookup", "HASH"),
                new ApiDtos.QueryPreset("leftmost-prefix", "Composite leftmost prefix", "Region/status/created composite prefix", "COMPOSITE"),
                new ApiDtos.QueryPreset("covering-index", "Covering summary", "Tenant/status summary index-only scan", "COVERING"),
                new ApiDtos.QueryPreset("partial-index", "Active partial index", "PENDING/IN_TRANSIT partial filtered lookup", "PARTIAL"),
                new ApiDtos.QueryPreset("full-text", "Courier-note full text", "GIN websearch full-text query", "GIN"),
                new ApiDtos.QueryPreset("venue-radius", "Venue radius", "PostGIS geography radius search", "GIST"),
                new ApiDtos.QueryPreset("dropoff-radius", "Dropoff radius", "PostGIS dropoff geography radius", "GIST"),
                new ApiDtos.QueryPreset("vector-similarity", "Venue vector similarity", "HNSW cosine nearest-neighbor search", "HNSW"),
                new ApiDtos.QueryPreset("bitmap-heap", "Bitmap heap scan", "Low-cardinality filter conjunction", "BITMAP"),
                new ApiDtos.QueryPreset("event-timeline", "Event timeline", "Append-heavy order event timeline", "CLUSTER")
        );
    }

    /** Runs EXPLAIN ANALYZE BUFFERS for the requested preset. */
    public ApiDtos.ExplainResponse explain(ApiDtos.ExplainRequest request) {
        PresetQuery preset = resolvePreset(request.preset(), request.parameters());
        String explainSql = "EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON) " + preset.sql();
        try {
            String json = preset.parameters().isEmpty()
                    ? jdbcTemplate.queryForObject(explainSql, String.class)
                    : jdbcTemplate.queryForObject(explainSql, String.class, preset.parameters().toArray());

            JsonNode root = objectMapper.readTree(json);
            JsonNode first = root.isArray() && !root.isEmpty() ? root.get(0) : root;
            JsonNode plan = first.has("Plan") ? first.get("Plan") : first;

            Map<String, Object> planMap = objectMapper.convertValue(plan, Map.class);
            List<String> scanTypes = new ArrayList<>();
            collectScanTypes(plan, scanTypes);

            long sharedHit = sumNodeNumber(plan, "Shared Hit Blocks");
            long sharedRead = sumNodeNumber(plan, "Shared Read Blocks");
            long heapFetches = sumNodeNumber(plan, "Heap Fetches");

            double planning = first.path("Planning Time").asDouble(0);
            double execution = first.path("Execution Time").asDouble(0);

            log.info("Explain preset={} executionMs={} scanTypes={}", request.preset(), execution, scanTypes);
            return new ApiDtos.ExplainResponse(request.preset(), preset.sql(), planning, execution,
                    sharedHit, sharedRead, heapFetches, scanTypes, planMap, json);
        } catch (JsonProcessingException | org.springframework.dao.DataAccessException exception) {
            throw new IllegalArgumentException("Could not explain preset '" + request.preset() + "': "
                    + exception.getMessage(), exception);
        }
    }

    /** Runs a geographic radius search and returns map-ready venue details. */
    public List<ApiDtos.VenueResponse> radius(double longitude, double latitude, double meters, int limit) {
        String sql = """
                SELECT v.id, v.name, v.category, v.city,
                       ST_X(v.location::geometry) AS longitude,
                       ST_Y(v.location::geometry) AS latitude,
                       ST_Distance(v.location, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography) AS distance_meters
                FROM venues v
                WHERE ST_DWithin(v.location, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?)
                ORDER BY distance_meters
                LIMIT ?
                """;
        return jdbcTemplate.query(sql, (rs, rowNum) -> new ApiDtos.VenueResponse(
                rs.getLong("id"), rs.getString("name"), rs.getString("category"), rs.getString("city"),
                rs.getDouble("longitude"), rs.getDouble("latitude"), rs.getDouble("distance_meters")),
                longitude, latitude, longitude, latitude, meters, Math.min(Math.max(limit, 1), 500));
    }

    private PresetQuery resolvePreset(String preset, Map<String, Object> parameters) {
        Map<String, Object> values = parameters == null ? Map.of() : parameters;
        return switch (preset) {
            case "time-range" -> new PresetQuery("""
                    SELECT id, tracking_code, created_at FROM dispatch_orders
                    WHERE created_at >= TIMESTAMP '2025-06-01 00:00:00+00'
                      AND created_at < TIMESTAMP '2025-06-08 00:00:00+00'
                    ORDER BY created_at DESC LIMIT 100
                    """, List.of());
            case "tracking-equality" -> new PresetQuery(
                    "SELECT * FROM dispatch_orders WHERE tracking_code = ?",
                    List.of(md5For(parametersOr(values, "trackingCode", "4242:order"))));
            case "leftmost-prefix" -> new PresetQuery("""
                    SELECT id, region_code, status, created_at FROM dispatch_orders
                    WHERE region_code = 'US-TX' AND status = 'DELIVERED'
                    ORDER BY created_at DESC LIMIT 100
                    """, List.of());
            case "covering-index" -> new PresetQuery("""
                    SELECT tenant_id, status, total_cents, eta_minutes
                    FROM dispatch_orders WHERE tenant_id = 7 AND status = 'DELIVERED'
                    """, List.of());
            case "partial-index" -> new PresetQuery("""
                    SELECT id, region_code, created_at FROM dispatch_orders
                    WHERE region_code = 'US-TX' AND status IN ('PENDING','IN_TRANSIT')
                    ORDER BY created_at DESC LIMIT 100
                    """, List.of());
            case "full-text" -> new PresetQuery("""
                    SELECT id, courier_notes FROM dispatch_orders
                    WHERE notes_tsv @@ websearch_to_tsquery('english', 'rare-signal')
                    LIMIT 100
                    """, List.of());
            case "venue-radius" -> new PresetQuery("""
                    SELECT id, name FROM venues
                    WHERE ST_DWithin(location, ST_SetSRID(ST_MakePoint(-97.7431,30.2672),4326)::geography, 5000)
                    LIMIT 100
                    """, List.of());
            case "dropoff-radius" -> new PresetQuery("""
                    SELECT id, tracking_code FROM dispatch_orders
                    WHERE ST_DWithin(dropoff_location, ST_SetSRID(ST_MakePoint(-97.7431,30.2672),4326)::geography, 5000)
                    LIMIT 100
                    """, List.of());
            case "vector-similarity" -> new PresetQuery("""
                    SELECT id, name, description_embedding <=> ?::vector AS distance
                    FROM venues ORDER BY description_embedding <=> ?::vector LIMIT 20
                    """, List.of(syntheticVector("RESTAURANT"), syntheticVector("RESTAURANT")));
            case "bitmap-heap" -> new PresetQuery("""
                    SELECT id, status, priority_tier FROM dispatch_orders
                    WHERE status = 'DELIVERED' AND priority_tier = 'EXPRESS'
                    LIMIT 500
                    """, List.of());
            case "event-timeline" -> new PresetQuery("""
                    SELECT * FROM dispatch_events WHERE order_id = 4242
                    ORDER BY recorded_at LIMIT 100
                    """, List.of());
            default -> throw new IllegalArgumentException("Unknown query preset: " + preset);
        };
    }

    private void collectScanTypes(JsonNode node, List<String> scanTypes) {
        if (node.has("Node Type")) {
            String scanType = node.get("Node Type").asText();
            if (!scanTypes.contains(scanType)) {
                scanTypes.add(scanType);
            }
        }
        if (node.has("Plans") && node.get("Plans").isArray()) {
            node.get("Plans").forEach(child -> collectScanTypes(child, scanTypes));
        }
    }

    private long sumNodeNumber(JsonNode node, String field) {
        long sum = node.has(field) ? node.get(field).asLong(0) : 0;
        if (node.has("Plans") && node.get("Plans").isArray()) {
            for (JsonNode child : node.get("Plans")) {
                sum += sumNodeNumber(child, field);
            }
        }
        return sum;
    }

    private Object parametersOr(Map<String, Object> values, String key, Object fallback) {
        return values.getOrDefault(key, fallback);
    }

    private String md5For(Object value) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("MD5");
            byte[] hash = digest.digest(value.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private String syntheticVector(String cluster) {
        StringBuilder vector = new StringBuilder("[");
        int clusterOffset = cluster.hashCode() & 31;
        for (int i = 1; i <= 384; i++) {
            if (i > 1) vector.append(',');
            vector.append(((i + clusterOffset) % 384) / 384.0);
        }
        return vector.append(']').toString();
    }

    private record PresetQuery(String sql, List<Object> parameters) {}
}
