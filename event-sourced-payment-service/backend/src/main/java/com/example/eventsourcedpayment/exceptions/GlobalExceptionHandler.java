package com.example.eventsourcedpayment.exceptions;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Maps payment and request failures to RFC 7807 problem responses.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    /**
     * Maps stale expected versions and idempotency reuse to conflicts.
     *
     * @param exception conflict
     * @param request current HTTP request
     * @return problem response
     */
    @ExceptionHandler({OptimisticConcurrencyException.class, IdempotencyConflictException.class})
    public ResponseEntity<ProblemDetail> handleConflict(
            RuntimeException exception,
            HttpServletRequest request) {
        return problem(
                HttpStatus.CONFLICT,
                exception instanceof OptimisticConcurrencyException
                        ? "OPTIMISTIC_CONCURRENCY"
                        : "IDEMPOTENCY_CONFLICT",
                exception.getMessage(),
                request);
    }

    /**
     * Maps an invariant violation to an unprocessable request.
     *
     * @param exception domain invariant failure
     * @param request current HTTP request
     * @return problem response
     */
    @ExceptionHandler(DomainInvariantException.class)
    public ResponseEntity<ProblemDetail> handleDomainInvariant(
            DomainInvariantException exception,
            HttpServletRequest request) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, exception.code(), exception.getMessage(), request);
    }

    /**
     * Maps an unknown payment to not found.
     *
     * @param exception missing payment
     * @param request current HTTP request
     * @return problem response
     */
    @ExceptionHandler(PaymentNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(
            PaymentNotFoundException exception,
            HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", exception.getMessage(), request);
    }

    /**
     * Maps request validation errors to a field-aware problem response.
     *
     * @param exception validation failure
     * @param request current HTTP request
     * @return problem response
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(
            MethodArgumentNotValidException exception,
            HttpServletRequest request) {
        final Map<String, String> fields = new LinkedHashMap<>();
        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            fields.put(error.getField(), error.getDefaultMessage());
        }
        final ResponseEntity<ProblemDetail> response = problem(
                HttpStatus.BAD_REQUEST,
                "REQUEST_VALIDATION_FAILED",
                "Request validation failed",
                request);
        response.getBody().setProperty("fields", fields);
        return response;
    }

    /**
     * Maps persistence infrastructure errors without exposing internals.
     *
     * @param exception persistence failure
     * @param request current HTTP request
     * @return problem response
     */
    @ExceptionHandler(PersistenceException.class)
    public ResponseEntity<ProblemDetail> handlePersistence(
            PersistenceException exception,
            HttpServletRequest request) {
        log.error("Payment persistence failed at {}", request.getRequestURI(), exception);
        return problem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "PAYMENT_PERSISTENCE_FAILED",
                "Payment persistence failed",
                request);
    }

    /**
     * Maps unexpected failures without exposing internal details.
     *
     * @param exception unexpected failure
     * @param request current HTTP request
     * @return problem response
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(
            Exception exception,
            HttpServletRequest request) {
        log.error("Unexpected payment-service failure at {}", request.getRequestURI(), exception);
        return problem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_SERVER_ERROR",
                "The request could not be completed",
                request);
    }

    private ResponseEntity<ProblemDetail> problem(
            HttpStatus status,
            String code,
            String detail,
            HttpServletRequest request) {
        final ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("about:blank"));
        problem.setTitle(status.getReasonPhrase());
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", code);
        problem.setProperty("correlationId", UUID.randomUUID().toString());
        return ResponseEntity.status(status).body(problem);
    }
}
