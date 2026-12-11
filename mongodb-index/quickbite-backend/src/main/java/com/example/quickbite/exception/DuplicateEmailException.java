package com.example.quickbite.exception;

/** Thrown when registering an email that already exists. */
public class DuplicateEmailException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param email the duplicate email
     */
    public DuplicateEmailException(final String email) {
        super("A user with email '" + email + "' already exists");
    }
}
