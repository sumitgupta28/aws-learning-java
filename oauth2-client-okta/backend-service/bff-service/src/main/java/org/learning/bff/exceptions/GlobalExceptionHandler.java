package org.learning.bff.exceptions;

import jakarta.servlet.http.HttpServletRequest;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps BFF and downstream failures to the browser-safe API contract. */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

  /**
   * Handles invalid request bodies.
   *
   * @param exception validation exception
   * @param request current request
   * @return normalized response
   */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ErrorResponse> handleValidation(
      final MethodArgumentNotValidException exception, final HttpServletRequest request) {
    final String message =
        exception.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
    return response(request, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
  }

  /**
   * Handles refresh-token and downstream authorization failures.
   *
   * @param request current request
   * @return 401 response
   */
  @ExceptionHandler({AuthenticationRequiredException.class, OAuth2AuthorizationException.class})
  ResponseEntity<ErrorResponse> handleAuthenticationRequired(final HttpServletRequest request) {
    return response(
        request, HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED", "Please sign in again");
  }

  /**
   * Handles a downstream service outage.
   *
   * @param request current request
   * @return 503 response
   */
  @ExceptionHandler(DownstreamServiceException.class)
  ResponseEntity<ErrorResponse> handleDownstreamUnavailable(final HttpServletRequest request) {
    return response(
        request,
        HttpStatus.SERVICE_UNAVAILABLE,
        "DOWNSTREAM_UNAVAILABLE",
        "The order service is temporarily unavailable");
  }

  /**
   * Handles normalized downstream HTTP responses.
   *
   * @param exception downstream response failure
   * @param request current request
   * @return mapped response
   */
  @ExceptionHandler(DownstreamResponseException.class)
  ResponseEntity<ErrorResponse> handleDownstreamResponse(
      final DownstreamResponseException exception, final HttpServletRequest request) {
    final HttpStatus status = HttpStatus.resolve(exception.status().value());
    return response(
        request,
        status == null ? HttpStatus.BAD_GATEWAY : status,
        exception.code(),
        exception.getMessage());
  }

  /**
   * Maps an unexpected failure without exposing implementation details.
   *
   * @param exception unexpected failure
   * @param request current request
   * @return normalized internal-server response
   */
  @ExceptionHandler(Exception.class)
  ResponseEntity<ErrorResponse> handleUnexpected(
      final Exception exception, final HttpServletRequest request) {
    log.error(
        "Unhandled BFF failure path={} correlationId={}",
        request.getRequestURI(),
        request.getHeader("X-Correlation-Id"),
        exception);
    return response(
        request,
        HttpStatus.INTERNAL_SERVER_ERROR,
        "INTERNAL_ERROR",
        "An unexpected error occurred");
  }

  private ResponseEntity<ErrorResponse> response(
      final HttpServletRequest request,
      final HttpStatus status,
      final String code,
      final String message) {
    return ResponseEntity.status(status)
        .body(
            ErrorResponse.of(
                status,
                code,
                message,
                request.getRequestURI(),
                request.getHeader("X-Correlation-Id")));
  }
}
