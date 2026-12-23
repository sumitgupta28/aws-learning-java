package com.example.eventsourcedpayment.exceptions;

/**
 * Signals an unexpected failure while publishing an outbox event.
 */
public class OutboxRelayException extends RuntimeException {

    /**
     * Creates a relay failure.
     *
     * @param message human-readable description
     */
    public OutboxRelayException(String message) {
        super(message);
    }
}
