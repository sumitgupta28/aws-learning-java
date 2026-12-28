package com.example.kubernetesprobs.exceptions;

import com.example.kubernetesprobs.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.UUID;

/**
 * Converts application API errors into a consistent response.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handles invalid request bodies and validation errors.
     *
     * @param exception source validation exception
     * @param request current servlet request
     * @return client error response
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            final MethodArgumentNotValidException exception,
            final HttpServletRequest request) {
        final String message = exception.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .findFirst()
                .orElse("Request validation failed");

        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, request);
    }

    /**
     * Handles invalid or unreadable JSON request bodies.
     *
     * @param exception source parsing exception
     * @param request current servlet request
     * @return client error response
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, InvalidDependencyStateException.class})
    public ResponseEntity<ErrorResponse> handleInvalidRequest(
            final RuntimeException exception,
            final HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "A valid state of UP or DOWN is required", request);
    }

    private ResponseEntity<ErrorResponse> error(
            final HttpStatus status,
            final String errorCode,
            final String message,
            final HttpServletRequest request) {
        final ErrorResponse body = new ErrorResponse(
                Instant.now(),
                status.value(),
                errorCode,
                message,
                request.getRequestURI(),
                UUID.randomUUID().toString());

        return ResponseEntity.status(status).body(body);
    }
}
