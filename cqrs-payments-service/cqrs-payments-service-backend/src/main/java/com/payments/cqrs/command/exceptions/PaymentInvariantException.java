package com.payments.cqrs.command.exceptions;

/**
 * Signals that a command violates a payment state or monetary invariant.
 */
public class PaymentInvariantException extends RuntimeException {

    private final String code;

    /**
     * Creates a payment invariant failure.
     *
     * @param code stable application error code
     * @param message human-readable description
     */
    public PaymentInvariantException(String code, String message) {
        super(message);
        this.code = code;
    }

    /**
     * Returns the stable application error code.
     *
     * @return error code
     */
    public String code() {
        return code;
    }
}
