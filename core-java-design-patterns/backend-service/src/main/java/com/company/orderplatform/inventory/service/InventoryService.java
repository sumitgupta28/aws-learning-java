package com.company.orderplatform.inventory.service;

import com.company.orderplatform.common.SnowflakeIdGenerator;
import com.company.orderplatform.inventory.dto.Reservation;
import com.company.orderplatform.order.exception.OrderValidationException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Reserves and releases product inventory with reversible operations.
 */
@Slf4j
@Service
public final class InventoryService {

    private static final int DEFAULT_STOCK = 100;

    private final SnowflakeIdGenerator idGenerator;
    private final ConcurrentMap<String, Integer> stock = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Reservation> reservations = new ConcurrentHashMap<>();

    /**
     * Creates the inventory service.
     *
     * @param idGenerator shared identifier generator
     */
    public InventoryService(final SnowflakeIdGenerator idGenerator) {
        this.idGenerator = idGenerator;
        stock.put("SKU-BOOK", DEFAULT_STOCK);
        stock.put("SKU-KEYBOARD", DEFAULT_STOCK);
        stock.put("SKU-MOUSE", DEFAULT_STOCK);
        stock.put("SKU-LAMP", DEFAULT_STOCK);
    }

    /**
     * Checks whether requested quantities are available.
     *
     * @param quantities requested quantities
     * @return {@code true} when all quantities are available
     */
    public boolean isAvailable(final Map<String, Integer> quantities) {
        return quantities.entrySet().stream()
                .allMatch(entry -> entry.getValue() > 0 && stock.getOrDefault(entry.getKey(), 0) >= entry.getValue());
    }

    /**
     * Atomically reserves requested quantities.
     *
     * @param orderId owning order identifier
     * @param quantities requested quantities
     * @return created reservation
     */
    public synchronized Reservation reserve(final String orderId, final Map<String, Integer> quantities) {
        if (!isAvailable(quantities)) {
            throw new OrderValidationException("Insufficient inventory for one or more products");
        }
        quantities.forEach((productId, quantity) -> stock.compute(productId, (ignored, current) -> current - quantity));
        final Reservation reservation = new Reservation(idGenerator.generate("RES"), orderId, quantities);
        reservations.put(reservation.reservationId(), reservation);
        log.info("Inventory reserved orderId={} reservationId={}", orderId, reservation.reservationId());
        return reservation;
    }

    /**
     * Releases a prior reservation if it is still active.
     *
     * @param reservationId reservation identifier
     */
    public synchronized void release(final String reservationId) {
        Optional.ofNullable(reservations.remove(reservationId)).ifPresent(reservation -> {
            reservation.quantities().forEach((productId, quantity) ->
                    stock.merge(productId, quantity, Integer::sum));
            log.info("Inventory released orderId={} reservationId={}",
                    reservation.orderId(), reservation.reservationId());
        });
    }

    /**
     * Returns currently available stock for tests and operational inspection.
     *
     * @param productId product identifier
     * @return available quantity
     */
    public int available(final String productId) {
        return stock.getOrDefault(productId, 0);
    }
}
