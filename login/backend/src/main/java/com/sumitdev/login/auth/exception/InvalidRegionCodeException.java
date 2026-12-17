package com.sumitdev.login.auth.exception;

/** Indicates that a submitted country code is absent or not a real ISO 3166-1 alpha-2 code. */
public class InvalidRegionCodeException extends RuntimeException {
    /** Creates a country-code validation exception. */
    public InvalidRegionCodeException() {
        super("regionCode must be a valid ISO 3166-1 alpha-2 country code");
    }
}
