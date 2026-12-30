package com.company.orderplatform.common;

import com.company.orderplatform.order.exception.InvalidOrderStateException;
import com.company.orderplatform.order.exception.OrderNotFoundException;
import com.company.orderplatform.order.exception.OrderValidationException;
import com.company.orderplatform.payment.service.PaymentFailedException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Converts application failures to a consistent HTTP error contract.
 */
@Slf4j
@RestControllerAdvice
public final class GlobalExceptionHandler {

    /**
     * Handles Jakarta Bean Validation failures.
     *
     * @param exception validation failure
     * @param request current request
     * @return bad-request response
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            final MethodArgumentNotValidException exception,
            final HttpServletRequest request) {
        final String message = exception.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .orElse("Request validation failed");
        return error(HttpStatus.BAD_REQUEST, "ORDER_VALIDATION_FAILED", message, request);
    }

    /**
     * Handles domain validation failures.
     *
     * @param exception validation failure
     * @param request current request
     * @return bad-request response
     */
    @ExceptionHandler(OrderValidationException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            final OrderValidationException exception,
            final HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "ORDER_VALIDATION_FAILED", exception.getMessage(), request);
    }

    /**
     * Handles unknown order identifiers.
     *
     * @param exception not-found failure
     * @param request current request
     * @return not-found response
     */
    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(
            final OrderNotFoundException exception,
            final HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", exception.getMessage(), request);
    }

    /**
     * Handles rejected payment attempts.
     *
     * @param exception payment failure
     * @param request current request
     * @return conflict response
     */
    @ExceptionHandler(PaymentFailedException.class)
    public ResponseEntity<ErrorResponse> handlePayment(
            final PaymentFailedException exception,
            final HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "PAYMENT_FAILED", exception.getMessage(), request);
    }

    /**
     * Handles rejected state transitions.
     *
     * @param exception transition failure
     * @param request current request
     * @return conflict response
     */
    @ExceptionHandler(InvalidOrderStateException.class)
    public ResponseEntity<ErrorResponse> handleState(
            final InvalidOrderStateException exception,
            final HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "INVALID_ORDER_STATE", exception.getMessage(), request);
    }

    /**
     * Handles unexpected failures without leaking internal details.
     *
     * @param exception unexpected failure
     * @param request current request
     * @return internal-server-error response
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(
            final Exception exception,
            final HttpServletRequest request) {
        log.error("Unhandled order-platform failure", exception);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Unexpected processing failure", request);
    }

    private ResponseEntity<ErrorResponse> error(
            final HttpStatus status,
            final String errorCode,
            final String message,
            final HttpServletRequest request) {
        final String correlationId = Optional.ofNullable(MDC.get("traceId"))
                .orElseGet(() -> Optional.ofNullable(request.getHeader(CorrelationIdFilter.HEADER_NAME))
                        .orElseGet(() -> UUID.randomUUID().toString()));
        log.warn("Request failed status={} errorCode={} correlationId={}",
                status.value(), errorCode, correlationId);
        return ResponseEntity.status(status).body(new ErrorResponse(
                Instant.now(), status.value(), errorCode, message, request.getRequestURI(), correlationId));
    }
}
