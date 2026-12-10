package com.geopulse.dispatch.exceptions;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

/** Maps index lab API failures to RFC 7807 problem details. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Handles unknown presets or invalid index operations. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException exception) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        detail.setTitle("Invalid index laboratory request");
        detail.setType(URI.create("https://geopulse.local/problems/invalid-request"));
        return detail;
    }
}
