package com.example.document.document.mapper;

import com.example.document.document.domain.DocumentRecord;
import com.example.document.document.dto.DocumentResponse;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Maps DynamoDB document records to API responses.
 */
@Component
public class DocumentMapper {

    /**
     * Converts a persisted record to a public response.
     *
     * @param document persisted record
     * @return API response
     */
    public DocumentResponse toResponse(final DocumentRecord document) {
        return new DocumentResponse(
                document.getDocumentId(),
                document.getFileName(),
                document.getContentType(),
                document.getSizeBytes(),
                document.getStatus(),
                document.getProcessedKey(),
                document.getThumbnailKey(),
                document.getMetadata() == null ? Map.of() : Map.copyOf(document.getMetadata()),
                document.getErrorMessage(),
                document.getCreatedAt(),
                document.getUpdatedAt());
    }
}
