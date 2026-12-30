package org.learning.bff.exceptions;

/** Indicates that the order service could not complete a request. */
public class DownstreamServiceException extends RuntimeException {

  /**
   * Creates a downstream failure.
   *
   * @param message safe failure summary
   * @param cause original failure
   */
  public DownstreamServiceException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
