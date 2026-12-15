package com.example.filterdemo.exception;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.redisson.client.RedisException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.List;

/** Converts API failures into RFC 7807 problem details. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handles malformed or missing request fields.
     *
     * @param exception validation failure
     * @return RFC 7807 validation problem
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(final MethodArgumentNotValidException exception) {
        final ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "One or more request fields are invalid");
        final List<String> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .toList();
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(problem);
    }

    /**
     * Handles invalid path, query, and method-level constraints.
     *
     * @param exception constraint failure
     * @return RFC 7807 validation problem
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(final ConstraintViolationException exception) {
        final ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "One or more path or query parameters are invalid");
        problem.setProperty("errors", exception.getConstraintViolations().stream()
                .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                .toList());
        return ResponseEntity.badRequest().body(problem);
    }

    /**
     * Handles invalid JSON request bodies.
     *
     * @param exception JSON conversion failure
     * @return RFC 7807 malformed-request problem
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadableBody(final HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST, "Malformed JSON request",
                "The request body could not be parsed"));
    }

    /**
     * Handles invalid service-level input combinations.
     *
     * @param exception validation failure
     * @return RFC 7807 bad-request problem
     */
    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ProblemDetail> handleInvalidRequest(final InvalidRequestException exception) {
        return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST, "Invalid request", exception.getMessage()));
    }

    /**
     * Handles a state conflict such as double booking a seat.
     *
     * @param exception conflict details
     * @return RFC 7807 conflict problem
     */
    @ExceptionHandler(RequestConflictException.class)
    public ResponseEntity<ProblemDetail> handleConflict(final RequestConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(problem(HttpStatus.CONFLICT, "Request conflicts with current state", exception.getMessage()));
    }

    /**
     * Handles requests for unknown resource state.
     *
     * @param exception not-found details
     * @return RFC 7807 not-found problem
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(final ResourceNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(problem(HttpStatus.NOT_FOUND, "Resource state not found", exception.getMessage()));
    }

    /**
     * Reports Redis failures without completing an operation that needs shared storage.
     *
     * @param exception Redis failure
     * @return service-unavailable problem
     */
    @ExceptionHandler(RedisException.class)
    public ResponseEntity<ProblemDetail> handleRedisFailure(final RedisException exception) {
        log.error("Redis operation failed", exception);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(problem(HttpStatus.SERVICE_UNAVAILABLE, "Storage unavailable",
                        "The Redis store could not be reached"));
    }

    /**
     * Handles unexpected service failures.
     *
     * @param exception unexpected failure
     * @return RFC 7807 server-error problem
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(final Exception exception) {
        log.error("Unhandled API failure", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(problem(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error",
                        "The request could not be completed"));
    }

    private ProblemDetail problem(final HttpStatus status, final String title, final String detail) {
        final ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create("https://example.com/problems/" + status.value()));
        return problem;
    }
}
