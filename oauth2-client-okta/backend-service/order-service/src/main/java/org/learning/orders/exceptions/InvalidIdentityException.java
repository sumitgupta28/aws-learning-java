package org.learning.orders.exceptions;

/** Indicates that a validated token lacks a usable owner identity. */
public class InvalidIdentityException extends RuntimeException {

  /** Creates the exception. */
  public InvalidIdentityException() {
    super("Authenticated token does not contain a usable email or subject");
  }
}
