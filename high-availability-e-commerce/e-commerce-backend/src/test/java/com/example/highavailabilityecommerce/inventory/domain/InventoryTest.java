package com.example.highavailabilityecommerce.inventory.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InventoryTest {

    @Test
    void reserveReducesAvailableInventory() {
        final Inventory inventory = inventory(5);

        inventory.reserve(3, Instant.parse("2026-01-02T00:00:00Z"));

        assertThat(inventory.getStockQuantity()).isEqualTo(2);
        assertThat(inventory.getUpdatedAt()).isEqualTo(Instant.parse("2026-01-02T00:00:00Z"));
    }

    @Test
    void reserveRejectsOverselling() {
        final Inventory inventory = inventory(2);

        assertThatThrownBy(() -> inventory.reserve(3, Instant.parse("2026-01-02T00:00:00Z")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Insufficient inventory");
        assertThat(inventory.getStockQuantity()).isEqualTo(2);
    }

    private Inventory inventory(final int stockQuantity) {
        return Inventory.builder()
                .productId(UUID.randomUUID())
                .stockQuantity(stockQuantity)
                .updatedAt(Instant.EPOCH)
                .build();
    }
}

