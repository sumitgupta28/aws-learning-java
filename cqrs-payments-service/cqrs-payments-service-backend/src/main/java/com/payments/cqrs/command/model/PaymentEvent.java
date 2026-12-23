package com.payments.cqrs.command.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Closed set of command-side payment events carried by the transactional outbox.
 */
public sealed interface PaymentEvent {

    /**
     * Returns the unique event identifier.
     *
     * @return event identifier
     */
    UUID eventId();

    /**
     * Returns the full post-command payment snapshot.
     *
     * @return payment snapshot
     */
    Payment payment();

    /**
     * Returns the event occurrence timestamp.
     *
     * @return occurrence timestamp
     */
    Instant occurredAt();

    /**
     * Returns the stable event discriminator.
     *
     * @return event type
     */
    String eventType();

    /**
     * Creates an authorized event for a full-state snapshot.
     *
     * @param payment payment snapshot
     * @param occurredAt event timestamp
     * @return authorized event
     */
    static PaymentEvent authorized(Payment payment, Instant occurredAt) {
        return new PaymentAuthorized(UUID.randomUUID(), payment, occurredAt);
    }

    /**
     * Creates a captured event for a full-state snapshot.
     *
     * @param payment payment snapshot
     * @param occurredAt event timestamp
     * @return captured event
     */
    static PaymentEvent captured(Payment payment, Instant occurredAt) {
        return new PaymentCaptured(UUID.randomUUID(), payment, occurredAt);
    }

    /**
     * Creates a partially refunded event for a full-state snapshot.
     *
     * @param payment payment snapshot
     * @param occurredAt event timestamp
     * @return partially refunded event
     */
    static PaymentEvent partiallyRefunded(Payment payment, Instant occurredAt) {
        return new PaymentPartiallyRefunded(UUID.randomUUID(), payment, occurredAt);
    }

    /**
     * Creates a fully refunded event for a full-state snapshot.
     *
     * @param payment payment snapshot
     * @param occurredAt event timestamp
     * @return refunded event
     */
    static PaymentEvent refunded(Payment payment, Instant occurredAt) {
        return new PaymentRefunded(UUID.randomUUID(), payment, occurredAt);
    }

    /**
     * Creates a cancellation event for a full-state snapshot.
     *
     * @param payment payment snapshot
     * @param occurredAt event timestamp
     * @return cancellation event
     */
    static PaymentEvent cancelled(Payment payment, Instant occurredAt) {
        return new PaymentCancelled(UUID.randomUUID(), payment, occurredAt);
    }

    /**
     * Represents successful payment authorization.
     */
    record PaymentAuthorized(UUID eventId, Payment payment, Instant occurredAt)
            implements PaymentEvent {

        /**
         * Validates the event payload.
         */
        public PaymentAuthorized {
            validate(eventId, payment, occurredAt);
        }

        @Override
        public String eventType() {
            return "PaymentAuthorized";
        }
    }

    /**
     * Represents successful full payment capture.
     */
    record PaymentCaptured(UUID eventId, Payment payment, Instant occurredAt)
            implements PaymentEvent {

        /**
         * Validates the event payload.
         */
        public PaymentCaptured {
            validate(eventId, payment, occurredAt);
        }

        @Override
        public String eventType() {
            return "PaymentCaptured";
        }
    }

    /**
     * Represents a partial cumulative refund.
     */
    record PaymentPartiallyRefunded(UUID eventId, Payment payment, Instant occurredAt)
            implements PaymentEvent {

        /**
         * Validates the event payload.
         */
        public PaymentPartiallyRefunded {
            validate(eventId, payment, occurredAt);
        }

        @Override
        public String eventType() {
            return "PaymentPartiallyRefunded";
        }
    }

    /**
     * Represents a complete cumulative refund.
     */
    record PaymentRefunded(UUID eventId, Payment payment, Instant occurredAt)
            implements PaymentEvent {

        /**
         * Validates the event payload.
         */
        public PaymentRefunded {
            validate(eventId, payment, occurredAt);
        }

        @Override
        public String eventType() {
            return "PaymentRefunded";
        }
    }

    /**
     * Represents payment cancellation.
     */
    record PaymentCancelled(UUID eventId, Payment payment, Instant occurredAt)
            implements PaymentEvent {

        /**
         * Validates the event payload.
         */
        public PaymentCancelled {
            validate(eventId, payment, occurredAt);
        }

        @Override
        public String eventType() {
            return "PaymentCancelled";
        }
    }

    private static void validate(UUID eventId, Payment payment, Instant occurredAt) {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(payment, "payment");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
