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
@SpringBootTest(properties = {
        "app.fintech.seeded-items[0]=merchant:custom-merchant",
        "app.fintech.seeded-items[1]=card:custom-card"
})
class FintechSeedOverrideTest {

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
    void configuredListReplacesDefaultSeeds() {
        assertThat(service.status().seededItems()).containsExactly("card:custom-card", "merchant:custom-merchant");
        assertThat(service.screen("CUSTOM-MERCHANT", "safe").reason()).isEqualTo("BANNED_MERCHANT");
        assertThat(service.screen("safe", "custom-card").reason()).isEqualTo("BANNED_CARD");
        assertThat(service.screen("merchant-fraud-001", "safe").authorized()).isTrue();
    }
}
