package com.example.highavailabilityecommerce.inventory.controller;

import com.example.highavailabilityecommerce.inventory.dto.InventoryResponse;
import com.example.highavailabilityecommerce.inventory.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes inventory read and administrative update endpoints.
 */
@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    /**
     * Creates the inventory controller.
     *
     * @param inventoryService inventory service
     */
    public InventoryController(final InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    /**
     * Gets current stock.
     *
     * @param productId product identifier
     * @return inventory state
     */
    @GetMapping("/{productId}")
    @Operation(summary = "Get inventory")
    @ApiResponse(responseCode = "200", description = "Inventory returned")
    public InventoryResponse getInventory(@PathVariable final UUID productId) {
        return inventoryService.getInventory(productId);
    }

}

