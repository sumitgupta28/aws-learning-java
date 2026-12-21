package com.example.document.document.dto;

/**
 * Document status with temporary original and processed download URLs.
 */
public record DocumentDetailResponse(
        DocumentResponse document,
        String originalUrl,
        String processedUrl,
        String thumbnailUrl) {
}
