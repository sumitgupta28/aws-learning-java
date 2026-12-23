package com.payments.cqrs.query.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Decoded keyset position for merchant payment pagination.
 *
 * @param merchantId merchant bound to the cursor
 * @param createdAt last returned creation timestamp
 * @param paymentId last returned payment identifier
 */
public record PaymentCursor(String merchantId, Instant createdAt, UUID paymentId) {
}
