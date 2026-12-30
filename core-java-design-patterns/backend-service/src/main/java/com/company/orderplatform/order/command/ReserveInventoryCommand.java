package com.company.orderplatform.order.command;

import com.company.orderplatform.inventory.dto.Reservation;
import com.company.orderplatform.inventory.service.InventoryService;
import java.util.Map;
import java.util.Optional;

/**
 * Reserves inventory and supports releasing it.
 */
public final class ReserveInventoryCommand implements OrderCommand<Reservation> {

    private final InventoryService inventoryService;
    private final String orderId;
    private final Map<String, Integer> quantities;
    private Reservation reservation;

    /**
     * Creates a reserve command.
     *
     * @param inventoryService inventory service
     * @param orderId owning order
     * @param quantities product quantities
     */
    public ReserveInventoryCommand(
            final InventoryService inventoryService,
            final String orderId,
            final Map<String, Integer> quantities) {
        this.inventoryService = inventoryService;
        this.orderId = orderId;
        this.quantities = Map.copyOf(quantities);
    }

    @Override
    public Reservation execute() {
        reservation = inventoryService.reserve(orderId, quantities);
        return reservation;
    }

    @Override
    public void undo() {
        Optional.ofNullable(reservation).ifPresent(value ->
                inventoryService.release(value.reservationId()));
    }
}
