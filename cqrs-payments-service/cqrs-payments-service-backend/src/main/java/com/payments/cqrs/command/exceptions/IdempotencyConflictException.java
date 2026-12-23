package com.payments.cqrs.command.exceptions;

/**
 * Signals that an idempotency key was reused with different immutable data.
 */
public class IdempotencyConflictException extends RuntimeException {

    private final String idempotencyKey;

    /**
     * Creates an idempotency conflict.
     *
     * @param idempotencyKey reused idempotency key
     */
    public IdempotencyConflictException(String idempotencyKey) {
        super("Idempotency key " + idempotencyKey + " was already used for different payment data");
        this.idempotencyKey = idempotencyKey;
    }

    /**
     * Returns the conflicting idempotency key.
     *
     * @return idempotency key
     */
    public String idempotencyKey() {
        return idempotencyKey;
    }
}
