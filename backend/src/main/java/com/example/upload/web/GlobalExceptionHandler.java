package com.example.upload.web;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import software.amazon.awssdk.core.exception.SdkException;

/**
 * Validation errors and {@code MaxUploadSizeExceededException} (413) are handled by the
 * {@link ResponseEntityExceptionHandler} base class; app-specific errors are mapped here.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(InvalidUploadException.class)
    ProblemDetail invalid(InvalidUploadException e) {
        log.warn("Rejected upload request: {}", e.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(UploadNotFoundException.class)
    ProblemDetail notFound(UploadNotFoundException e) {
        log.warn("Not found: {}", e.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(SdkException.class)
    ProblemDetail storage(SdkException e) {
        log.error("S3 call failed", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, "Storage error: " + e.getMessage());
    }
}
