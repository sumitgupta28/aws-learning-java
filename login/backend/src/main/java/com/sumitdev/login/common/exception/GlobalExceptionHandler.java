package com.sumitdev.login.common.exception;

import com.sumitdev.login.auth.exception.InvalidCredentialsException;
import com.sumitdev.login.auth.exception.InvalidRegionCodeException;
import com.sumitdev.login.auth.exception.RefreshTokenException;
import com.sumitdev.login.user.exception.UserNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.List;
import java.util.Map;

/** Converts API and domain failures into RFC 7807 problem documents. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final URI AUTHENTICATION_TYPE = URI.create("urn:problem:authentication");
    private static final URI VALIDATION_TYPE = URI.create("urn:problem:validation");

    /**
     * Handles authentication and refresh failures.
     *
     * @param exception authentication exception
     * @return RFC 7807 unauthorized problem
     */
    @ExceptionHandler({InvalidCredentialsException.class, RefreshTokenException.class, UserNotFoundException.class})
    public ProblemDetail handleAuthentication(RuntimeException exception) {
        log.warn("Authentication request rejected: {}", exception.getClass().getSimpleName());
        return problem(HttpStatus.UNAUTHORIZED, AUTHENTICATION_TYPE, exception.getMessage());
    }

    /**
     * Handles Jakarta Validation failures without exposing internal state.
     *
     * @param exception validation exception
     * @return RFC 7807 validation problem with field errors
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException exception) {
        List<Map<String, String>> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> Map.of(
                        "field", error.getField(),
                        "message", error.getDefaultMessage() == null ? "Invalid value" : error.getDefaultMessage()))
                .toList();
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, VALIDATION_TYPE, "Request validation failed");
        problem.setProperty("errors", errors);
        return problem;
    }

    /**
     * Handles invalid country-code values used outside a request DTO.
     *
     * @param exception country-code validation exception
     * @return RFC 7807 bad-request problem
     */
    @ExceptionHandler(InvalidRegionCodeException.class)
    public ProblemDetail handleInvalidRegionCode(InvalidRegionCodeException exception) {
        return problem(HttpStatus.BAD_REQUEST, VALIDATION_TYPE, exception.getMessage());
    }

    /**
     * Handles a missing refresh-region request header.
     *
     * @param exception missing-header exception
     * @return RFC 7807 bad-request problem
     */
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ProblemDetail handleMissingHeader(MissingRequestHeaderException exception) {
        return problem(HttpStatus.BAD_REQUEST, VALIDATION_TYPE, exception.getMessage());
    }

    /**
     * Handles duplicate-registration races safely.
     *
     * @param exception persistence constraint exception
     * @return generic conflict problem
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleConflict(DataIntegrityViolationException exception) {
        log.info("Duplicate or conflicting write rejected");
        return problem(HttpStatus.CONFLICT, URI.create("urn:problem:conflict"), "Request could not be completed");
    }

    /**
     * Handles unexpected failures without leaking implementation details.
     *
     * @param exception unexpected exception
     * @return RFC 7807 internal-server-error problem
     */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception) {
        log.error("Unexpected request failure", exception);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, URI.create("urn:problem:internal"),
                "An unexpected error occurred");
    }

    private static ProblemDetail problem(HttpStatus status, URI type, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(type);
        problem.setTitle(status.getReasonPhrase());
        return problem;
    }
}
