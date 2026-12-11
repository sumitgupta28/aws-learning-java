package com.example.sharding.exception;

import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Returns consistent RFC 7807 problem responses for API errors. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Converts invalid inputs and unsafe migration transitions into a 400 response.
     *
     * @param exception the invalid request
     * @return bad request problem details
     */
    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ProblemDetail handleInvalidRequest(final RuntimeException exception) {
        log.warn("Rejected request: {}", exception.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    /**
     * Converts bean-validation failures into a 400 response.
     *
     * @param exception validation exception
     * @return validation problem details
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(final MethodArgumentNotValidException exception) {
        final String detail = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("Request validation failed: {}", detail);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    /**
     * Reports a failed PostgreSQL or Redis operation without returning a success-shaped response.
     *
     * @param exception storage exception
     * @return service unavailable problem details
     */
    @ExceptionHandler(DataAccessException.class)
    public ProblemDetail handleStorageFailure(final DataAccessException exception) {
        log.error("A shard database or Redis operation failed", exception);
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, "A database or topology-coordinator operation failed");
    }
}
