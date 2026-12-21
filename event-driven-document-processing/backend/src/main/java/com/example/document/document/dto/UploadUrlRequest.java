package com.example.document.document.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * File details needed to create a direct-upload URL.
 */
@Schema(description = "Document upload request")
public record UploadUrlRequest(
        @Schema(example = "invoice.pdf") @NotBlank @Size(max = 255) String fileName,
        @Schema(example = "application/pdf") @NotBlank @Size(max = 100) String contentType,
        @Schema(example = "524288") @NotNull @Positive Long sizeBytes) {
}
