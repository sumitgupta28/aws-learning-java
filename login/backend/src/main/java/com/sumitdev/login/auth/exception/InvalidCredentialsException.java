package com.sumitdev.login.auth.exception;

/** Indicates authentication failure without revealing which credential was invalid. */
public class InvalidCredentialsException extends RuntimeException {

    /** Creates a generic invalid-credentials exception. */
    public InvalidCredentialsException() {
        super("Invalid email or password");
    }
}
