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
        "app.fintech.seeded-items[1]=card:5555555555554444"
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
        assertThat(service.status().seededItems())
                .containsExactly("card:5555555555554444", "merchant:custom-merchant");
        assertThat(service.screen("CUSTOM-MERCHANT", "4111111111111111").reason())
                .isEqualTo("BANNED_MERCHANT");
        assertThat(service.screen("safe", "5555555555554444").reason()).isEqualTo("BANNED_CARD");
        assertThat(service.screen("merchant-fraud-001", "4111111111111111").authorized()).isTrue();
    }
}
