package com.example.highavailabilityecommerce.exception;

import com.example.highavailabilityecommerce.common.ConflictException;
import com.example.highavailabilityecommerce.common.NotFoundException;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * Converts application errors into RFC 7807 problem responses.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handles missing resources.
     *
     * @param exception missing resource error
     * @return problem response
     */
    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(final NotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    /**
     * Handles request conflicts.
     *
     * @param exception conflict error
     * @return problem response
     */
    @ExceptionHandler({ConflictException.class, IllegalStateException.class})
    public ProblemDetail handleConflict(final RuntimeException exception) {
        return problem(HttpStatus.CONFLICT, exception.getMessage());
    }

    /**
     * Handles validation failures.
     *
     * @param exception validation error
     * @return problem response
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(final MethodArgumentNotValidException exception) {
        final String detail = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .findFirst()
                .orElse("Request validation failed");
        return problem(HttpStatus.BAD_REQUEST, detail);
    }

    /**
     * Handles malformed input values.
     *
     * @param exception invalid value error
     * @return problem response
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleBadRequest(final IllegalArgumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    private ProblemDetail problem(final HttpStatus status, final String detail) {
        final ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("about:blank"));
        return problem;
    }
}

