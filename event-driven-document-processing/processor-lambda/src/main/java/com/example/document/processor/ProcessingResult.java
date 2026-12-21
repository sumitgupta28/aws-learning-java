package com.example.document.processor;

import java.util.Map;

/**
 * Processed S3 keys and metadata produced for a document.
 *
 * @param processedKey primary processed object key
 * @param thumbnailKey optional thumbnail object key
 * @param metadata extracted metadata
 */
public record ProcessingResult(
        String processedKey,
        String thumbnailKey,
        Map<String, String> metadata) {
}
