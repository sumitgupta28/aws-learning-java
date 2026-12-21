package com.example.document.exception;

import com.example.document.document.exception.DocumentNotFoundException;
import com.example.document.document.exception.InvalidDocumentException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import software.amazon.awssdk.core.exception.SdkException;

import java.net.URI;
import java.util.stream.Collectors;

/**
 * Maps document and infrastructure failures to RFC 7807 responses.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handles absent document identifiers.
     *
     * @param exception missing-document failure
     * @return problem detail
     */
    @ExceptionHandler(DocumentNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(final DocumentNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Document not found", exception.getMessage());
    }

    /**
     * Handles invalid upload metadata.
     *
     * @param exception upload validation failure
     * @return problem detail
     */
    @ExceptionHandler(InvalidDocumentException.class)
    public ResponseEntity<ProblemDetail> handleInvalidDocument(final InvalidDocumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid document", exception.getMessage());
    }

    /**
     * Handles Jakarta request validation.
     *
     * @param exception binding failure
     * @return problem detail
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(final MethodArgumentNotValidException exception) {
        final String detail = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return problem(HttpStatus.BAD_REQUEST, "Validation failed", detail);
    }

    /**
     * Handles AWS SDK availability failures.
     *
     * @param exception SDK failure
     * @return problem detail
     */
    @ExceptionHandler(SdkException.class)
    public ResponseEntity<ProblemDetail> handleSdkFailure(final SdkException exception) {
        log.error("AWS SDK request failed", exception);
        return problem(HttpStatus.BAD_GATEWAY, "AWS storage unavailable",
                "The document storage service could not complete the request");
    }

    private ResponseEntity<ProblemDetail> problem(
            final HttpStatus status,
            final String title,
            final String detail) {
        final ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create("https://example.com/problems/" + title
                .toLowerCase().replace(' ', '-')));
        return ResponseEntity.status(status).body(problem);
    }
}
