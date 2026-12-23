package com.example.eventsourcedpayment.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Records an unsuccessful payment authorization.
 *
 * @param eventId unique event identifier
 * @param paymentId payment aggregate identifier
 * @param declineCode provider decline code
 * @param reason human-readable decline reason
 * @param occurredAt event timestamp
 */
public record PaymentAuthorizationFailed(
        UUID eventId,
        UUID paymentId,
        String declineCode,
        String reason,
        Instant occurredAt
) implements PaymentEvent {
}
