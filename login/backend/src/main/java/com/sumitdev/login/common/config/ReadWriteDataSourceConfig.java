package com.sumitdev.login.common.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.LazyConnectionDataSourceProxy;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.util.Map;

/** Routes read-only transactions to the regional replica and writes to the primary database. */
@Configuration
@ConditionalOnProperty(name = "app.database-routing.enabled", havingValue = "true")
public class ReadWriteDataSourceConfig {
    private static final String PRIMARY = "primary";
    private static final String REPLICA = "replica";

    /**
     * Creates the primary writer data source.
     *
     * @param properties routing connection settings
     * @return primary PostgreSQL data source
     */
    @Bean(name = "primaryDataSource")
    public DataSource primaryDataSource(DatabaseRoutingProperties properties) {
        return create(properties.primary(), "login-primary", false);
    }

    /**
     * Creates the regional read-replica data source.
     *
     * @param properties routing connection settings
     * @return read-only PostgreSQL data source
     */
    @Bean(name = "replicaDataSource")
    public DataSource replicaDataSource(DatabaseRoutingProperties properties) {
        return create(properties.replica(), "login-replica", true);
    }

    /**
     * Creates the lazily resolved transaction-aware routing data source.
     *
     * @param primary primary writer
     * @param replica regional reader
     * @return application-facing data source
     */
    @Bean
    @Primary
    public DataSource dataSource(@Qualifier("primaryDataSource") DataSource primary,
                                 @Qualifier("replicaDataSource") DataSource replica) {
        ReadWriteRoutingDataSource routing = new ReadWriteRoutingDataSource();
        routing.setDefaultTargetDataSource(primary);
        routing.setTargetDataSources(Map.of(PRIMARY, primary, REPLICA, replica));
        routing.afterPropertiesSet();
        return new LazyConnectionDataSourceProxy(routing);
    }

    private static DataSource create(DatabaseRoutingProperties.Connection connection, String poolName,
                                     boolean readOnly) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(connection.url());
        config.setReadOnly(readOnly);
        config.setUsername(connection.username());
        config.setPassword(connection.password());
        config.setDriverClassName(connection.driverClassName());
        config.setPoolName(poolName);
        config.setMaximumPoolSize(10);
        return new HikariDataSource(config);
    }

    private static final class ReadWriteRoutingDataSource extends AbstractRoutingDataSource {
        @Override
        protected Object determineCurrentLookupKey() {
            return TransactionSynchronizationManager.isCurrentTransactionReadOnly() ? REPLICA : PRIMARY;
        }
    }
}
