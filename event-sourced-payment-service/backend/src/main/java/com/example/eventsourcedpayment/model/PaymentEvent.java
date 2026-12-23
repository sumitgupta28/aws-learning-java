package com.example.eventsourcedpayment.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Common contract for all immutable events in the payment event stream.
 */
public sealed interface PaymentEvent permits
        PaymentInitiated,
        PaymentAuthorized,
        PaymentAuthorizationFailed,
        PaymentCaptured,
        PaymentRefunded,
        PaymentCancelled {

    /**
     * Returns the globally unique event identifier.
     *
     * @return event identifier
     */
    UUID eventId();

    /**
     * Returns the payment aggregate identifier.
     *
     * @return payment identifier
     */
    UUID paymentId();

    /**
     * Returns when the domain event occurred.
     *
     * @return event timestamp
     */
    Instant occurredAt();
}
