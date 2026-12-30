package org.learning.orders.exceptions;

import jakarta.servlet.http.HttpServletRequest;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps order-service failures to one safe API contract. */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

  /**
   * Handles request validation failures.
   *
   * @param exception validation exception
   * @param request current request
   * @return normalized validation response
   */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ErrorResponse> handleValidation(
      final MethodArgumentNotValidException exception, final HttpServletRequest request) {
    final String details =
        exception.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
    return response(request, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", details);
  }

  /**
   * Handles a valid JWT that lacks a supported owner claim.
   *
   * @param exception identity exception
   * @param request current request
   * @return normalized unauthorized response
   */
  @ExceptionHandler(InvalidIdentityException.class)
  ResponseEntity<ErrorResponse> handleInvalidIdentity(
      final InvalidIdentityException exception, final HttpServletRequest request) {
    return response(
        request,
        HttpStatus.UNAUTHORIZED,
        "INVALID_IDENTITY",
        "Authenticated identity cannot own orders");
  }

  /**
   * Maps an unexpected failure without exposing internal details.
   *
   * @param exception unexpected failure
   * @param request current request
   * @return normalized internal-server response
   */
  @ExceptionHandler(Exception.class)
  ResponseEntity<ErrorResponse> handleUnexpected(
      final Exception exception, final HttpServletRequest request) {
    log.error(
        "Unhandled order-service failure path={} correlationId={}",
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
