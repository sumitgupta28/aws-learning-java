package com.example.eventsourcedpayment.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * Records successful authorization of a payment.
 *
 * @param eventId unique event identifier
 * @param paymentId payment aggregate identifier
 * @param authorizationRef authorization provider reference
 * @param authorizedAmount amount approved by the authorizer
 * @param expiresAt authorization expiration time
 * @param occurredAt event timestamp
 */
public record PaymentAuthorized(
        UUID eventId,
        UUID paymentId,
        String authorizationRef,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal authorizedAmount,
        Instant expiresAt,
        Instant occurredAt
) implements PaymentEvent {
}
