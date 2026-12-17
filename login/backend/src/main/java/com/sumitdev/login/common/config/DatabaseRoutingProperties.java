package com.sumitdev.login.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Connection settings for the Phase 2 write-primary and read-replica data sources. */
@ConfigurationProperties(prefix = "app.database-routing")
public record DatabaseRoutingProperties(
        boolean enabled,
        Connection primary,
        Connection replica
) {
    /** JDBC connection settings for one database role. */
    public record Connection(
            String url,
            String username,
            String password,
            String driverClassName
    ) {
    }
}
