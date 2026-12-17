package com.sumitdev.login.user.exception;

/** Indicates that an authenticated user no longer exists. */
public class UserNotFoundException extends RuntimeException {

    /** Creates a user-not-found exception. */
    public UserNotFoundException() {
        super("User not found");
    }
}
