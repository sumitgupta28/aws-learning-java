package org.learning.bff.exceptions;

/** Indicates that the BFF cannot provide a usable downstream authorization grant. */
public class AuthenticationRequiredException extends RuntimeException {

  /**
   * Creates the exception.
   *
   * @param message safe failure summary
   * @param cause original authorization failure
   */
  public AuthenticationRequiredException(final String message, final Throwable cause) {
    super(message, cause);
  }

  /** Creates an authentication failure without an underlying cause. */
  public AuthenticationRequiredException(final String message) {
    super(message);
  }
}
