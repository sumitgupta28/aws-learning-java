package com.geopulse.dispatch.service;

import com.geopulse.dispatch.dto.ApiDtos;
import com.geopulse.dispatch.model.IndexCatalog;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/** Manages the live PostgreSQL index catalog and lab DDL operations. */
@Slf4j
@Service
public class IndexLabService {
    private final JdbcTemplate jdbcTemplate;

    /** Creates the service. */
    public IndexLabService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Lists catalog entries with live existence and relation-size telemetry. */
    public List<ApiDtos.IndexDefinition> findAll() {
        return IndexCatalog.all().stream().map(definition -> {
            boolean enabled = false;
            long size = 0;
            if ("BITMAP".equals(definition.indexType())) {
                Boolean statusExists = jdbcTemplate.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND indexname = 'idx_orders_status_bitmap')",
                        Boolean.class);
                Boolean priorityExists = jdbcTemplate.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND indexname = 'idx_orders_priority_bitmap')",
                        Boolean.class);
                enabled = Boolean.TRUE.equals(statusExists) && Boolean.TRUE.equals(priorityExists);
            } else {
                Boolean exists = jdbcTemplate.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND indexname = ?)",
                        Boolean.class, definition.indexName());
                enabled = Boolean.TRUE.equals(exists);
                if (enabled) {
                    try {
                        Long relationSize = jdbcTemplate.queryForObject(
                                "SELECT pg_relation_size(?::regclass)", Long.class, definition.indexName());
                        size = relationSize == null ? 0 : relationSize;
                    } catch (DataAccessException ignored) {
                        size = 0;
                    }
                }
            }
            return new ApiDtos.IndexDefinition(definition.indexName(), definition.indexType(),
                    definition.tableName(), definition.ddl(), enabled, size,
                    definition.realWorldAnalogy(), definition.targetQueryPreset());
        }).toList();
    }

    /** Creates a cataloged index. */
    public ApiDtos.LabActionResponse enable(String indexName) {
        IndexCatalog.IndexDefinition definition = IndexCatalog.get(indexName);
        if (definition == null) {
            throw new IllegalArgumentException("Unknown index: " + indexName);
        }
        if ("BITMAP".equals(definition.indexType())) {
            try {
                jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_orders_status_bitmap ON dispatch_orders(status)");
                jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_orders_priority_bitmap ON dispatch_orders(priority_tier)");
                jdbcTemplate.execute("ANALYZE dispatch_orders");
                log.info("Enabled bitmap demonstration support indexes");
                return new ApiDtos.LabActionResponse("enable", indexName, true,
                        "Created status and priority B-Tree support indexes for Bitmap Heap Scan comparison.");
            } catch (DataAccessException exception) {
                return new ApiDtos.LabActionResponse("enable", indexName, false,
                        exception.getMostSpecificCause().getMessage());
            }
        }
        try {
            jdbcTemplate.execute("DROP INDEX IF EXISTS " + definition.indexName());
            jdbcTemplate.execute(definition.ddl());
            jdbcTemplate.execute("ANALYZE " + definition.tableName());
            log.info("Created index={} type={} table={}", indexName, definition.indexType(), definition.tableName());
            return new ApiDtos.LabActionResponse("enable", indexName, true,
                    "Index created and table analyzed.");
        } catch (DataAccessException exception) {
            log.error("Could not create index={}", indexName, exception);
            return new ApiDtos.LabActionResponse("enable", indexName, false, exception.getMostSpecificCause().getMessage());
        }
    }

    /** Drops a cataloged index. */
    public ApiDtos.LabActionResponse disable(String indexName) {
        IndexCatalog.IndexDefinition definition = IndexCatalog.get(indexName);
        if (definition == null) {
            throw new IllegalArgumentException("Unknown index: " + indexName);
        }
        if ("BITMAP".equals(definition.indexType())) {
            try {
                jdbcTemplate.execute("DROP INDEX IF EXISTS idx_orders_status_bitmap");
                jdbcTemplate.execute("DROP INDEX IF EXISTS idx_orders_priority_bitmap");
                jdbcTemplate.execute("ANALYZE dispatch_orders");
                return new ApiDtos.LabActionResponse("disable", indexName, true,
                        "Dropped bitmap demonstration support indexes.");
            } catch (DataAccessException exception) {
                return new ApiDtos.LabActionResponse("disable", indexName, false,
                        exception.getMostSpecificCause().getMessage());
            }
        }
        if ("CLUSTER".equals(definition.indexType())) {
            return new ApiDtos.LabActionResponse("disable", indexName, false,
                    "Cluster demonstration also uses idx_dispatch_events_order_id. Disable it by name: idx_dispatch_events_order_id.");
        }
        try {
            jdbcTemplate.execute("DROP INDEX IF EXISTS " + definition.indexName());
            log.info("Dropped index={}", indexName);
            return new ApiDtos.LabActionResponse("disable", indexName, true, "Index dropped.");
        } catch (DataAccessException exception) {
            return new ApiDtos.LabActionResponse("disable", indexName, false, exception.getMostSpecificCause().getMessage());
        }
    }

    /** Creates the event timeline index, clusters it, and analyzes the table. */
    public ApiDtos.LabActionResponse clusterEvents() {
        try {
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_dispatch_events_order_id ON dispatch_events(order_id)");
            jdbcTemplate.execute("CLUSTER dispatch_events USING idx_dispatch_events_order_id");
            jdbcTemplate.execute("ANALYZE dispatch_events");
            return new ApiDtos.LabActionResponse("cluster", "idx_dispatch_events_order_id", true,
                    "dispatch_events clustered by order_id and analyzed.");
        } catch (DataAccessException exception) {
            return new ApiDtos.LabActionResponse("cluster", "idx_dispatch_events_order_id", false,
                    exception.getMostSpecificCause().getMessage());
        }
    }
}
