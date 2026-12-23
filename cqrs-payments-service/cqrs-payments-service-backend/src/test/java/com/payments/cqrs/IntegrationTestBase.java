package com.payments.cqrs;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Boots the full service against an isolated PostgreSQL container.
 */
@SpringBootTest(properties = {
        "app.outbox.enabled=false",
        "app.outbox.max-retries=2",
        "app.outbox.initial-backoff=1ms",
        "app.outbox.maximum-backoff=1ms",
        "app.query.cursor-secret=integration-test-cursor-secret"
})
public abstract class IntegrationTestBase {

    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cqrs_payments")
            .withUsername("cqrs")
            .withPassword("cqrs");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    /**
     * Supplies container JDBC coordinates to Spring and Flyway.
     *
     * @param registry dynamic property registry
     */
    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    /**
     * Removes state while retaining migrated schemas and indexes.
     */
    @BeforeEach
    protected void cleanDatabase() {
        jdbcTemplate.execute("""
                TRUNCATE TABLE
                    write_model.outbox_events,
                    write_model.payments,
                    read_model.payment_summary_view
                """);
    }
}
