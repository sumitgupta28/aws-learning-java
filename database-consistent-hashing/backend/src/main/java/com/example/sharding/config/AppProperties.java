package com.example.sharding.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Application configuration.
 *
 * @param shards            shard connection settings
 * @param cors              CORS configuration
 * @param apiRequestLogging API request logging configuration
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Shards shards, Cors cors, ApiRequestLogging apiRequestLogging) {

    /**
     * Four local PostgreSQL shard ports.
     *
     * @param pgShard1 port for pg-shard-1
     * @param pgShard2 port for pg-shard-2
     * @param pgShard3 port for pg-shard-3
     * @param pgShard4 port for pg-shard-4
     */
    public record Shards(Port pgShard1, Port pgShard2, Port pgShard3, Port pgShard4) {
    }

    /**
     * PostgreSQL shard port.
     *
     * @param port host port
     */
    public record Port(int port) {
    }

    /**
     * CORS settings.
     *
     * @param allowedOrigin the allowed browser origin
     */
    public record Cors(String allowedOrigin) {
    }

    /**
     * API request logging settings.
     *
     * @param excludedPaths request paths that should not be logged
     */
    public record ApiRequestLogging(List<String> excludedPaths) {
    }
}
