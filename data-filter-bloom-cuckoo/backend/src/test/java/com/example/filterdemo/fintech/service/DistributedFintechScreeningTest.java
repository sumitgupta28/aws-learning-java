package com.example.filterdemo.fintech.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.filterdemo.fintech.config.FintechSeedProperties;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;

@EnabledIfEnvironmentVariable(named = "REDIS_INTEGRATION_TESTS", matches = "true")
class DistributedFintechScreeningTest {

    @Test
    void sharesBlocksAndRebuildsFilterAcrossIndependentClients() throws Exception {
        final String prefix = "filter-demo:test:" + UUID.randomUUID();
        final Config config = new Config();
        config.useSingleServer().setAddress(System.getenv().getOrDefault(
                "FINTECH_REDIS_ADDRESS", "redis://localhost:6388"));
        final RedissonClient firstClient = Redisson.create(config);
        final RedissonClient secondClient = Redisson.create(config);
        try {
            final FintechSeedProperties seeds = new FintechSeedProperties(List.of("merchant:seed"));
            final FintechScreeningService first = new FintechScreeningService(1000, 0.01, seeds, firstClient, prefix);
            final FintechScreeningService second = new FintechScreeningService(1000, 0.01, seeds, secondClient, prefix);
            first.initializeSeedData();
            second.initializeSeedData();

            assertThat(first.block(null, "5555555555554444").added()).isTrue();
            assertThat(second.screen("safe", "5555555555554444").reason()).isEqualTo("BANNED_CARD");
            assertThat(second.block(null, "5555555555554444").added()).isFalse();
            assertThat(second.status().addedItems()).containsExactly("card:5555555555554444");
            assertThat(second.remove(null, "5555555555554444").removed()).isTrue();
            assertThat(first.screen("safe", "5555555555554444").authorized()).isTrue();
            assertThat(firstClient.<String>getBloomFilter(prefix + ":bloom")
                    .contains("card:5555555555554444")).isFalse();
            assertThat(first.block(null, "5555555555554444").added()).isTrue();

            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                final var firstInsert = executor.submit(() -> first.block("concurrent", null).added());
                final var secondInsert = executor.submit(() -> second.block("concurrent", null).added());
                assertThat(List.of(firstInsert.get(), secondInsert.get())).containsExactlyInAnyOrder(true, false);
            }

            firstClient.getBloomFilter(prefix + ":bloom").delete();
            first.initializeSeedData();
            assertThat(second.screen("safe", "5555555555554444").reason()).isEqualTo("BANNED_CARD");
            assertThat(secondClient.<String>getBloomFilter(prefix + ":bloom")
                    .contains("card:5555555555554444")).isTrue();

            final FintechScreeningService mismatch = new FintechScreeningService(2000, 0.01, seeds, secondClient, prefix);
            assertThatThrownBy(mismatch::initializeSeedData)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("parameters do not match");

            firstClient.getMap(prefix + ":blocked").delete();
            assertThatThrownBy(() -> second.screen("safe", "5555555555554444"))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("block list is missing");
            assertThatThrownBy(second::initializeSeedData)
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("block list is missing");
        } finally {
            firstClient.getKeys().deleteByPattern(prefix + ":*");
            secondClient.shutdown();
            firstClient.shutdown();
        }
    }
}
