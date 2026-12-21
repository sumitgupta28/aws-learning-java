package com.example.document.document.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * Presigned upload details and the pending document identifier.
 */
@Schema(description = "Presigned direct-upload response")
public record UploadUrlResponse(
        String documentId,
        String objectKey,
        String uploadUrl,
        Instant expiresAt) {
}
