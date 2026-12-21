package com.example.document.document.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;

import java.time.Instant;
import java.util.Map;

/**
 * DynamoDB representation of an uploaded document.
 */
@DynamoDbBean
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class DocumentRecord {
    @Getter(onMethod_ = @DynamoDbPartitionKey)
    private String documentId;
    private String fileName;
    private String contentType;
    private Long sizeBytes;
    private String ingestKey;
    private String processedKey;
    private String thumbnailKey;
    private DocumentStatus status;
    private Map<String, String> metadata;
    private String errorMessage;
    private Instant createdAt;
    private Instant updatedAt;
}
