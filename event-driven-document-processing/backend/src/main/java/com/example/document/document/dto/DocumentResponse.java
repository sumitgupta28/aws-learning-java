package com.example.document.document.dto;

import com.example.document.document.domain.DocumentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Map;

/**
 * Public document status returned by list operations.
 */
@Schema(description = "Document processing status")
public record DocumentResponse(
        String documentId,
        String fileName,
        String contentType,
        long sizeBytes,
        DocumentStatus status,
        String processedKey,
        String thumbnailKey,
        Map<String, String> metadata,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt) {
}
