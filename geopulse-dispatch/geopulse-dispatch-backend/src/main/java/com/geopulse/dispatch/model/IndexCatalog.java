package com.geopulse.dispatch.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** In-memory catalog of managed index lab definitions. */
public final class IndexCatalog {
    private static final Map<String, IndexDefinition> DEFINITIONS = new LinkedHashMap<>();

    static {
        add("idx_orders_created_at", "B-TREE", "dispatch_orders",
                "CREATE INDEX idx_orders_created_at ON dispatch_orders (created_at DESC)",
                "Time-range filtering and sorted pagination", "time-range");
        add("idx_orders_tracking_hash", "HASH", "dispatch_orders",
                "CREATE INDEX idx_orders_tracking_hash ON dispatch_orders USING HASH (tracking_code)",
                "Strict equality lookup", "tracking-equality");
        add("idx_orders_region_status_created", "COMPOSITE", "dispatch_orders",
                "CREATE INDEX idx_orders_region_status_created ON dispatch_orders (region_code, status, created_at DESC)",
                "Leftmost-prefix multi-column filtering", "leftmost-prefix");
        add("idx_orders_covering_summary", "COVERING", "dispatch_orders",
                "CREATE INDEX idx_orders_covering_summary ON dispatch_orders (tenant_id, status) INCLUDE (total_cents, eta_minutes)",
                "Index-only scans without heap fetches", "covering-index");
        add("idx_orders_active_partial", "PARTIAL", "dispatch_orders",
                "CREATE INDEX idx_orders_active_partial ON dispatch_orders (region_code, created_at DESC) WHERE status IN ('PENDING', 'IN_TRANSIT')",
                "Index only active rows for a skewed workload", "partial-index");
        add("idx_orders_notes_gin", "GIN", "dispatch_orders",
                "CREATE INDEX idx_orders_notes_gin ON dispatch_orders USING GIN (notes_tsv)",
                "Full-text inverted delivery-note search", "full-text");
        add("idx_venues_location_gist", "GIST", "venues",
                "CREATE INDEX idx_venues_location_gist ON venues USING GIST (location)",
                "Venue radius and geospatial containment", "venue-radius");
        add("idx_orders_dropoff_gist", "GIST", "dispatch_orders",
                "CREATE INDEX idx_orders_dropoff_gist ON dispatch_orders USING GIST (dropoff_location)",
                "Dropoff radius and proximity filtering", "dropoff-radius");
        add("idx_venues_embedding_hnsw", "HNSW", "venues",
                "CREATE INDEX idx_venues_embedding_hnsw ON venues USING hnsw (description_embedding vector_cosine_ops) WITH (m = 16, ef_construction = 64)",
                "Approximate nearest-neighbor semantic similarity", "vector-similarity");
        add("idx_dispatch_events_order_id", "CLUSTER", "dispatch_events",
                "CREATE INDEX idx_dispatch_events_order_id ON dispatch_events(order_id)",
                "Physical clustering for ordered timeline scans", "event-timeline");
        add("bitmap_low_cardinality", "BITMAP", "dispatch_orders",
                "No dedicated index: combined low-cardinality predicates demonstrate Bitmap Index/Heap Scan",
                "Bitmap heap scan behavior with low-cardinality filters", "bitmap-heap");
    }

    private static void add(String name, String type, String table, String ddl, String analogy, String preset) {
        DEFINITIONS.put(name, new IndexDefinition(name, type, table, ddl, analogy, preset));
    }

    public static IndexDefinition get(String name) {
        return DEFINITIONS.get(name);
    }

    public static List<IndexDefinition> all() {
        return List.copyOf(DEFINITIONS.values());
    }

    public record IndexDefinition(String indexName, String indexType, String tableName, String ddl,
                                  String realWorldAnalogy, String targetQueryPreset) {}
}
