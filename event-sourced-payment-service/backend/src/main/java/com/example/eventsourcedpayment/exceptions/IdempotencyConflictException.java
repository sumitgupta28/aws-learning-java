package com.example.eventsourcedpayment.exceptions;

/**
 * Signals that an idempotency key was reused with a different command payload.
 */
public class IdempotencyConflictException extends RuntimeException {

    /**
     * Creates an idempotency-key conflict.
     *
     * @param idempotencyKey reused key
     */
    public IdempotencyConflictException(String idempotencyKey) {
        super("Idempotency key " + idempotencyKey + " was already used for a different payment");
    }
}
