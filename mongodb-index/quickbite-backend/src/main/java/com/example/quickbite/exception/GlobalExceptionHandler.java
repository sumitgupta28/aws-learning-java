package com.example.quickbite.exception;

import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps exceptions to RFC 7807 problem responses. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handles missing resources.
     *
     * @param ex the exception
     * @return a 404 problem
     */
    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(final NotFoundException ex) {
        log.warn("Not found: {}", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /**
     * Handles duplicate registrations.
     *
     * @param ex the exception
     * @return a 409 problem
     */
    @ExceptionHandler(DuplicateEmailException.class)
    public ProblemDetail handleDuplicate(final DuplicateEmailException ex) {
        log.warn("Duplicate registration: {}", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    /**
     * Handles rejected one-time codes.
     *
     * @param ex the exception
     * @return a 401 problem
     */
    @ExceptionHandler(InvalidCodeException.class)
    public ProblemDetail handleInvalidCode(final InvalidCodeException ex) {
        log.warn("Code rejected: {}", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    /**
     * Handles bean validation failures and bad parameters.
     *
     * @param ex the exception
     * @return a 400 problem
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(final MethodArgumentNotValidException ex) {
        final String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + " " + e.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("Validation failed: {}", detail);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    /**
     * Handles invalid arguments raised by services.
     *
     * @param ex the exception
     * @return a 400 problem
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleBadRequest(final IllegalArgumentException ex) {
        log.warn("Bad request: {}", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }
}
