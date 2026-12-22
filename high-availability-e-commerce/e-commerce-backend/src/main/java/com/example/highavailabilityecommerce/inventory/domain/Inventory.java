package com.example.highavailabilityecommerce.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Current stock for one product.
 */
@Entity
@Table(name = "inventory")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Inventory {

    @Id
    @Column(name = "product_id")
    private UUID productId;

    @Column(name = "stock_quantity", nullable = false)
    private int stockQuantity;

    @Version
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Reserves available stock.
     *
     * @param quantity requested quantity
     * @param updatedAt update timestamp
     */
    public void reserve(final int quantity, final Instant updatedAt) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        if (stockQuantity < quantity) {
            throw new IllegalStateException("Insufficient inventory for product " + productId);
        }
        stockQuantity -= quantity;
        this.updatedAt = updatedAt;
    }

    /**
     * Replaces the managed stock quantity.
     *
     * @param stockQuantity new stock quantity
     * @param updatedAt update timestamp
     */
    public void setStockQuantity(final int stockQuantity, final Instant updatedAt) {
        if (stockQuantity < 0) {
            throw new IllegalArgumentException("Stock quantity cannot be negative");
        }
        this.stockQuantity = stockQuantity;
        this.updatedAt = updatedAt;
    }
}

