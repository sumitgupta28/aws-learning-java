package com.company.orderplatform.order.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Snapshot used to restore an order after compensation.
 *
 * @param state prior state
 * @param paymentId prior payment identifier
 * @param discount prior discount
 * @param tax prior tax
 * @param restoredAt snapshot time
 */
public record OrderMemento(
        OrderState state,
        String paymentId,
        BigDecimal discount,
        BigDecimal tax,
        Instant restoredAt) {
}
