package com.company.orderplatform.common;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * Standard response returned for API failures.
 *
 * @param timestamp failure time
 * @param status HTTP status
 * @param errorCode stable application error code
 * @param message safe failure description
 * @param path request path
 * @param correlationId request correlation identifier
 */
@Schema(description = "Standard API error response")
public record ErrorResponse(
        @Schema(example = "2026-12-30T10:00:00Z") Instant timestamp,
        @Schema(example = "400") int status,
        @Schema(example = "ORDER_VALIDATION_FAILED") String errorCode,
        @Schema(example = "Order lines must not be empty") String message,
        @Schema(example = "/api/v1/orders") String path,
        @Schema(example = "6be9b63a-0e1c-4f0e-aedc-bf98fc83f2dc") String correlationId) {
}
