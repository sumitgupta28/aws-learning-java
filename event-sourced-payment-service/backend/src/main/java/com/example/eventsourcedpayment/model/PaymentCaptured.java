package com.example.eventsourcedpayment.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * Records funds captured from an authorized payment.
 *
 * @param eventId unique event identifier
 * @param paymentId payment aggregate identifier
 * @param captureRef capture provider reference
 * @param capturedAmount amount captured by this event
 * @param occurredAt event timestamp
 */
public record PaymentCaptured(
        UUID eventId,
        UUID paymentId,
        String captureRef,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal capturedAmount,
        Instant occurredAt
) implements PaymentEvent {
}
