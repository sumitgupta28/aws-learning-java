package com.example.eventsourcedpayment.exceptions;

/**
 * Signals that a payment command violates an aggregate invariant.
 */
public class DomainInvariantException extends RuntimeException {

    private final String code;

    /**
     * Creates a domain invariant exception.
     *
     * @param code stable machine-readable error code
     * @param message human-readable description
     */
    public DomainInvariantException(String code, String message) {
        super(message);
        this.code = code;
    }

    /**
     * Returns the stable machine-readable error code.
     *
     * @return error code
     */
    public String code() {
        return code;
    }
}
