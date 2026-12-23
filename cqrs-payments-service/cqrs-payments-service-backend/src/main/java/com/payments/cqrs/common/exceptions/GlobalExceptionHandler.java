package com.payments.cqrs.common.exceptions;

import com.payments.cqrs.command.exceptions.IdempotencyConflictException;
import com.payments.cqrs.command.exceptions.OptimisticConcurrencyException;
import com.payments.cqrs.command.exceptions.PaymentInvariantException;
import com.payments.cqrs.command.exceptions.PaymentPersistenceException;
import com.payments.cqrs.query.exceptions.InvalidCursorException;
import com.payments.cqrs.query.exceptions.PaymentNotFoundException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Maps command failures to RFC 7807 problem responses.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Handles request bean-validation failures.
     *
     * @param exception validation failure
     * @param request current request
     * @return RFC 7807 validation problem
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
     * Handles malformed JSON or scalar conversion failures.
     *
     * @param exception malformed request
     * @param request current request
     * @return RFC 7807 request problem
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ProblemDetail> handleUnreadableRequest(
            Exception exception,
            HttpServletRequest request) {
        return problem(
                HttpStatus.BAD_REQUEST,
                "REQUEST_VALIDATION_FAILED",
                "The request body or path parameters are invalid",
                request);
    }

    /**
     * Handles missing command-side payments.
     *
     * @param exception missing payment failure
     * @param request current request
     * @return RFC 7807 not-found problem
     */
    @ExceptionHandler(com.payments.cqrs.command.exceptions.PaymentNotFoundException.class)
    public ResponseEntity<ProblemDetail> handlePaymentNotFound(
            com.payments.cqrs.command.exceptions.PaymentNotFoundException exception,
            HttpServletRequest request) {
        final ResponseEntity<ProblemDetail> response = problem(
                HttpStatus.NOT_FOUND,
                "PAYMENT_NOT_FOUND",
                exception.getMessage(),
                request);
        response.getBody().setProperty("paymentId", exception.paymentId());
        return response;
    }

    /**
     * Handles projected payments that are not yet available.
     *
     * @param exception missing projected payment
     * @param request current request
     * @return RFC 7807 not-found problem
     */
    @ExceptionHandler(PaymentNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleProjectedPaymentNotFound(
            PaymentNotFoundException exception,
            HttpServletRequest request) {
        final ResponseEntity<ProblemDetail> response = problem(
                HttpStatus.NOT_FOUND,
                "PAYMENT_NOT_FOUND",
                exception.getMessage(),
                request);
        response.getBody().setProperty("paymentId", exception.paymentId());
        return response;
    }

    /**
     * Handles invalid request parameters and pagination constraints.
     *
     * @param exception validation failure
     * @param request current request
     * @return RFC 7807 validation problem
     */
    @ExceptionHandler({ConstraintViolationException.class, InvalidCursorException.class})
    public ResponseEntity<ProblemDetail> handleRequestConstraint(
            Exception exception,
            HttpServletRequest request) {
        final ResponseEntity<ProblemDetail> response = problem(
                HttpStatus.BAD_REQUEST,
                "REQUEST_VALIDATION_FAILED",
                exception instanceof InvalidCursorException
                        ? exception.getMessage()
                        : "Request validation failed",
                request);
        if (exception instanceof ConstraintViolationException violationException) {
            final Map<String, String> fields = new LinkedHashMap<>();
            for (ConstraintViolation<?> violation : violationException.getConstraintViolations()) {
                fields.put(violation.getPropertyPath().toString(), violation.getMessage());
            }
            response.getBody().setProperty("fields", fields);
        }
        return response;
    }

    /**
     * Handles stale aggregate versions.
     *
     * @param exception concurrency conflict
     * @param request current request
     * @return RFC 7807 conflict problem
     */
    @ExceptionHandler(OptimisticConcurrencyException.class)
    public ResponseEntity<ProblemDetail> handleOptimisticConcurrency(
            OptimisticConcurrencyException exception,
            HttpServletRequest request) {
        final ResponseEntity<ProblemDetail> response = problem(
                HttpStatus.CONFLICT,
                "OPTIMISTIC_CONCURRENCY_CONFLICT",
                exception.getMessage(),
                request);
        response.getBody().setProperty("paymentId", exception.paymentId());
        return response;
    }

    /**
     * Handles conflicting idempotency-key reuse.
     *
     * @param exception idempotency conflict
     * @param request current request
     * @return RFC 7807 conflict problem
     */
    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ProblemDetail> handleIdempotencyConflict(
            IdempotencyConflictException exception,
            HttpServletRequest request) {
        final ResponseEntity<ProblemDetail> response = problem(
                HttpStatus.CONFLICT,
                "IDEMPOTENCY_CONFLICT",
                "The idempotency key was already used for different payment data",
                request);
        response.getBody().setProperty("idempotencyKey", exception.idempotencyKey());
        return response;
    }

    /**
     * Handles invalid payment state and money operations.
     *
     * @param exception domain invariant failure
     * @param request current request
     * @return RFC 7807 unprocessable-entity problem
     */
    @ExceptionHandler(PaymentInvariantException.class)
    public ResponseEntity<ProblemDetail> handleInvariant(
            PaymentInvariantException exception,
            HttpServletRequest request) {
        return problem(
                HttpStatus.UNPROCESSABLE_ENTITY,
                exception.code(),
                exception.getMessage(),
                request);
    }

    /**
     * Handles persistence and serialization failures without exposing internals.
     *
     * @param exception persistence failure
     * @param request current request
     * @return RFC 7807 server problem
     */
    @ExceptionHandler({PaymentPersistenceException.class, DataAccessException.class})
    public ResponseEntity<ProblemDetail> handlePersistence(
            Exception exception,
            HttpServletRequest request) {
        LOG.atError()
                .setCause(exception)
                .addKeyValue("path", request.getRequestURI())
                .log("Payment persistence failed");
        return problem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_ERROR",
                "The payment command could not be persisted",
                request);
    }

    /**
     * Handles unexpected failures without exposing internal details.
     *
     * @param exception unexpected failure
     * @param request current request
     * @return RFC 7807 server problem
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(
            Exception exception,
            HttpServletRequest request) {
        LOG.atError()
                .setCause(exception)
                .addKeyValue("path", request.getRequestURI())
                .log("Unexpected payment-service failure");
        return problem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_ERROR",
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
