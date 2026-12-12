package com.example.paginationlab.exceptions;

import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Converts validation, cursor, and malformed request errors into RFC 7807 responses.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handles an invalid opaque cursor.
     *
     * @param exception cursor failure
     * @return RFC 7807 bad-request response
     */
    @ExceptionHandler(InvalidCursorException.class)
    public ProblemDetail handleInvalidCursor(final InvalidCursorException exception) {
        final ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Invalid cursor", exception.getMessage());
        problem.setType(URI.create("https://example.com/problems/invalid-cursor"));
        return problem;
    }

    /**
     * Handles request-body validation failures.
     *
     * @param exception validation failure
     * @return RFC 7807 response with per-field errors
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleBodyValidation(final MethodArgumentNotValidException exception) {
        final Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(error -> errors.put(error.getField(), error.getDefaultMessage()));
        final ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Validation failed", "Request validation failed");
        problem.setProperty("errors", errors);
        return problem;
    }

    /**
     * Handles request parameter and programmatic validation failures.
     *
     * @param exception validation failure
     * @return RFC 7807 bad-request response
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleParameterValidation(final ConstraintViolationException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", exception.getMessage());
    }

    /**
     * Handles invalid Java-level request arguments.
     *
     * @param exception argument failure
     * @return RFC 7807 bad-request response
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(final IllegalArgumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", exception.getMessage());
    }

    private ProblemDetail problem(final HttpStatus status, final String title, final String detail) {
        final ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
