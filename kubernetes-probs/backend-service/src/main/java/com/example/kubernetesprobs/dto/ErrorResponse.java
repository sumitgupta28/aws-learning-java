package com.example.kubernetesprobs.dto;

import java.time.Instant;

/**
 * Standard response returned for API errors.
 *
 * @param timestamp error occurrence time
 * @param status HTTP status code
 * @param errorCode machine-readable error code
 * @param message human-readable message
 * @param path request path
 * @param correlationId request correlation identifier
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String errorCode,
        String message,
        String path,
        String correlationId) {
}
