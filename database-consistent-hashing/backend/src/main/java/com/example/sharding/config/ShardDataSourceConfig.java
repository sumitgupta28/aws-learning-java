package com.example.sharding.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/** Configures the four independent PostgreSQL connection pools and their named JDBC templates. */
@Configuration
public class ShardDataSourceConfig {

    private static final String JDBC_URL = "jdbc:postgresql://localhost:%d/user_profiles";
    private final AppProperties properties;

    /**
     * Creates the shard data-source configuration.
     *
     * @param properties application configuration
     */
    public ShardDataSourceConfig(final AppProperties properties) {
        this.properties = properties;
    }

    /** @return pool for shard 1 */
    @Bean(name = "pgShard1DataSource", destroyMethod = "close")
    public HikariDataSource pgShard1DataSource() {
        return createDataSource("pg-shard-1", properties.shards().pgShard1().port());
    }

    /** @return pool for shard 2 */
    @Bean(name = "pgShard2DataSource", destroyMethod = "close")
    public HikariDataSource pgShard2DataSource() {
        return createDataSource("pg-shard-2", properties.shards().pgShard2().port());
    }

    /** @return pool for shard 3 */
    @Bean(name = "pgShard3DataSource", destroyMethod = "close")
    public HikariDataSource pgShard3DataSource() {
        return createDataSource("pg-shard-3", properties.shards().pgShard3().port());
    }

    /** @return pool for shard 4 */
    @Bean(name = "pgShard4DataSource", destroyMethod = "close")
    public HikariDataSource pgShard4DataSource() {
        return createDataSource("pg-shard-4", properties.shards().pgShard4().port());
    }

    /**
     * Creates the shard-to-JDBC-template lookup used by repositories and services.
     *
     * @param shard1 shard 1 pool
     * @param shard2 shard 2 pool
     * @param shard3 shard 3 pool
     * @param shard4 shard 4 pool
     * @return immutable map keyed by shard id
     */
    @Bean
    public Map<String, JdbcTemplate> shardJdbcTemplates(
            @Qualifier("pgShard1DataSource") final HikariDataSource shard1,
            @Qualifier("pgShard2DataSource") final HikariDataSource shard2,
            @Qualifier("pgShard3DataSource") final HikariDataSource shard3,
            @Qualifier("pgShard4DataSource") final HikariDataSource shard4) {
        final Map<String, JdbcTemplate> templates = new LinkedHashMap<>();
        templates.put("pg-shard-1", new JdbcTemplate(shard1));
        templates.put("pg-shard-2", new JdbcTemplate(shard2));
        templates.put("pg-shard-3", new JdbcTemplate(shard3));
        templates.put("pg-shard-4", new JdbcTemplate(shard4));
        return Map.copyOf(templates);
    }

    private HikariDataSource createDataSource(final String poolName, final int port) {
        final HikariConfig config = new HikariConfig();
        config.setPoolName(poolName);
        config.setJdbcUrl(JDBC_URL.formatted(port));
        config.setUsername("postgres");
        config.setPassword("password");
        config.setMaximumPoolSize(10);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(5_000);
        return new HikariDataSource(config);
    }
}
