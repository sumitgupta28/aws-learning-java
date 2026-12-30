package com.company.orderplatform.order.validation;

import com.company.orderplatform.inventory.service.CatalogService;
import com.company.orderplatform.inventory.service.InventoryService;
import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import com.company.orderplatform.order.dto.OrderLineRequest;
import com.company.orderplatform.order.exception.OrderValidationException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Validates product existence and aggregate inventory availability.
 */
@Component
public final class InventoryValidationHandler extends OrderValidationHandler {

    private final CatalogService catalogService;
    private final InventoryService inventoryService;

    /**
     * Creates the inventory validation handler.
     *
     * @param catalogService guarded catalog
     * @param inventoryService inventory service
     */
    public InventoryValidationHandler(
            final CatalogService catalogService,
            final InventoryService inventoryService) {
        this.catalogService = catalogService;
        this.inventoryService = inventoryService;
    }

    @Override
    protected void doValidate(final OrderCheckoutRequest request) {
        final Map<String, Integer> quantities = new HashMap<>();
        request.lines().forEach(line -> collect(line, quantities));
        if (!inventoryService.isAvailable(quantities)) {
            throw new OrderValidationException("Insufficient inventory for requested products");
        }
    }

    private void collect(final OrderLineRequest line, final Map<String, Integer> quantities) {
        if ("ITEM".equals(line.type())) {
            if (catalogService.findById(line.productId()).isEmpty()) {
                throw new OrderValidationException("Unknown product: " + line.productId());
            }
            quantities.merge(line.productId(), line.quantity(), Integer::sum);
        } else {
            line.children().forEach(child -> collect(child, quantities));
        }
    }
}
