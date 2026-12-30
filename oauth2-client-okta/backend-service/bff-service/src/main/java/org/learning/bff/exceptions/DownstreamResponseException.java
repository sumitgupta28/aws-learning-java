package org.learning.bff.exceptions;

import org.springframework.http.HttpStatusCode;

/** Preserves a normalized downstream error status without exposing provider details. */
public class DownstreamResponseException extends RuntimeException {

  private final HttpStatusCode status;
  private final String code;

  /**
   * Creates a downstream response failure.
   *
   * @param status downstream status
   * @param code normalized stable code
   * @param message safe message
   */
  public DownstreamResponseException(
      final HttpStatusCode status, final String code, final String message) {
    super(message);
    this.status = status;
    this.code = code;
  }

  /**
   * Returns the downstream status.
   *
   * @return downstream status
   */
  public HttpStatusCode status() {
    return status;
  }

  /**
   * Returns the stable error code.
   *
   * @return error code
   */
  public String code() {
    return code;
  }
}
