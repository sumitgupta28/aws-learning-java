package com.example.eventsourcedpayment.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * Records a refund against captured funds.
 *
 * @param eventId unique event identifier
 * @param paymentId payment aggregate identifier
 * @param refundRef refund provider reference
 * @param refundedAmount amount refunded by this event
 * @param reason refund reason
 * @param occurredAt event timestamp
 */
public record PaymentRefunded(
        UUID eventId,
        UUID paymentId,
        String refundRef,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal refundedAmount,
        String reason,
        Instant occurredAt
) implements PaymentEvent {
}
