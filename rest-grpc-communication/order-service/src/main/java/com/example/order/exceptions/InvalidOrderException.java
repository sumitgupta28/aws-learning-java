package com.example.order.exceptions;

/** Business validation failure that bean validation cannot express (e.g. total mismatch). */
public class InvalidOrderException extends RuntimeException {

    public InvalidOrderException(String message) {
        super(message);
    }
}
