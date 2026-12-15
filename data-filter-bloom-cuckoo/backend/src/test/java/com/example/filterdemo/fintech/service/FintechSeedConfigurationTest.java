package com.example.filterdemo.fintech.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.util.UUID;

@EnabledIfEnvironmentVariable(named = "REDIS_INTEGRATION_TESTS", matches = "true")
@SpringBootTest
class FintechSeedConfigurationTest {

    private static final String PREFIX = "filter-demo:test:" + UUID.randomUUID();

    @DynamicPropertySource
    static void properties(final DynamicPropertyRegistry registry) {
        registry.add("app.fintech.redis-key-prefix", () -> PREFIX);
        registry.add("app.ticketing.redis-key-prefix", () -> PREFIX + ":ticketing");
    }

    @Autowired
    private FintechScreeningService service;

    @Autowired
    private RedissonClient redisson;

    @AfterEach
    void cleanUp() {
        redisson.getKeys().deleteByPattern(PREFIX + ":*");
    }

    @Test
    void applicationYamlSeedsAllDefaultItems() {
        assertThat(service.status().seededItems()).containsExactlyInAnyOrder(
                "merchant:merchant-fraud-001", "merchant:merchant-sanctions-7",
                "card:card-hash-stolen-001", "card:card-hash-chargeback-7");
        assertThat(service.screen("merchant-sanctions-7", "safe").reason()).isEqualTo("BANNED_MERCHANT");
        assertThat(service.screen("safe", "card-hash-stolen-001").reason()).isEqualTo("BANNED_CARD");
    }
}
