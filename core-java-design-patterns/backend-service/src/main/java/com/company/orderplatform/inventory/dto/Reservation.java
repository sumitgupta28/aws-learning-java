package com.company.orderplatform.inventory.dto;

import java.util.Map;

/**
 * Reversible inventory reservation.
 *
 * @param reservationId unique reservation identifier
 * @param orderId owning order
 * @param quantities quantities keyed by product identifier
 */
public record Reservation(String reservationId, String orderId, Map<String, Integer> quantities) {

    /**
     * Creates a reservation with an immutable quantity map.
     */
    public Reservation {
        quantities = Map.copyOf(quantities);
    }
}
