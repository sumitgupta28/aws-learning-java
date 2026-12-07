package com.example.redissentinel.user.exception;

public class DuplicateUserException extends RuntimeException {
    public DuplicateUserException(String email) {
        super("Email already exists: " + email);
    }
}
