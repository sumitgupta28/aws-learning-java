package com.example.outbox.order;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * @param simulateFailure demo only: makes the outbox relay fail every send for this order's event,
 *                        so the event walks through retries and ends up DEAD
 */
public record PlaceOrderRequest(@NotBlank String bookIsbn, @NotNull @DecimalMin("0.01") BigDecimal price,
        boolean simulateFailure) {
}
