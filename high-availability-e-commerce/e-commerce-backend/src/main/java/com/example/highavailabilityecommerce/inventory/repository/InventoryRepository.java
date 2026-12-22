package com.example.highavailabilityecommerce.inventory.repository;

import com.example.highavailabilityecommerce.inventory.domain.Inventory;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides persistence access for inventory records.
 */
public interface InventoryRepository extends JpaRepository<Inventory, UUID> {
}

