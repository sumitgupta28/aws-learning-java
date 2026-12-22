package com.example.highavailabilityecommerce.inventory.service;

import com.example.highavailabilityecommerce.common.NotFoundException;
import com.example.highavailabilityecommerce.inventory.domain.Inventory;
import com.example.highavailabilityecommerce.inventory.dto.InventoryResponse;
import com.example.highavailabilityecommerce.inventory.dto.UpdateInventoryRequest;
import com.example.highavailabilityecommerce.inventory.repository.InventoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns inventory state independently from product catalog data.
 */
@Service
@Transactional(readOnly = true)
public class InventoryService implements InventoryGateway {

    private final InventoryRepository inventoryRepository;
    private final Clock clock;

    /**
     * Creates the inventory service.
     *
     * @param inventoryRepository inventory repository
     * @param clock UTC clock
     */
    public InventoryService(final InventoryRepository inventoryRepository, final Clock clock) {
        this.inventoryRepository = inventoryRepository;
        this.clock = clock;
    }

    @Override
    public InventoryResponse getInventory(final UUID productId) {
        return inventoryRepository.findById(productId)
                .map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("Inventory not found for product: " + productId));
    }

    @Override
    @Transactional
    public InventoryResponse reserve(final UUID productId, final int quantity) {
        final Inventory inventory = inventoryRepository.findById(productId)
                .orElseThrow(() -> new NotFoundException("Inventory not found for product: " + productId));
        inventory.reserve(quantity, Instant.now(clock));
        return toResponse(inventory);
    }

    /**
     * Replaces available stock for an administrative caller.
     *
     * @param productId product identifier
     * @param request stock update
     * @return updated stock state
     */
    @Transactional
    public InventoryResponse updateInventory(final UUID productId, final UpdateInventoryRequest request) {
        final Inventory inventory = inventoryRepository.findById(productId)
                .orElseThrow(() -> new NotFoundException("Inventory not found for product: " + productId));
        inventory.setStockQuantity(request.availableQuantity(), Instant.now(clock));
        return toResponse(inventory);
    }

    private InventoryResponse toResponse(final Inventory inventory) {
        return new InventoryResponse(
                inventory.getProductId(),
                inventory.getStockQuantity(),
                inventory.getUpdatedAt()
        );
    }
}

