package org.learning.orders.exceptions;

import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * Standard order-service error body.
 *
 * @param timestamp response creation time
 * @param status HTTP status
 * @param code stable machine-readable code
 * @param message safe user-facing message
 * @param path request path
 * @param correlationId request correlation identifier
 */
public record ErrorResponse(
    Instant timestamp, int status, String code, String message, String path, String correlationId) {

  /**
   * Builds an error response with a usable correlation identifier.
   *
   * @param status HTTP status
   * @param code stable code
   * @param message safe message
   * @param path request path
   * @param correlationId optional incoming correlation ID
   * @return complete response
   */
  public static ErrorResponse of(
      final HttpStatus status,
      final String code,
      final String message,
      final String path,
      final String correlationId) {
    final String effectiveCorrelationId =
        correlationId == null || correlationId.isBlank()
            ? UUID.randomUUID().toString()
            : correlationId;
    return new ErrorResponse(
        Instant.now(), status.value(), code, message, path, effectiveCorrelationId);
  }
}
