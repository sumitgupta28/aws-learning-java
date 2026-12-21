package com.example.document.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * AWS resource names and endpoint settings for the document feature.
 *
 * @param region AWS region
 * @param endpoint optional local service endpoint
 * @param presignEndpoint optional browser-accessible endpoint for presigned URLs
 * @param ingestBucket raw upload bucket
 * @param processedBucket processed asset bucket
 * @param documentsTable DynamoDB document table
 * @param presignDuration presigned URL lifetime
 */
@ConfigurationProperties(prefix = "app.aws")
public record AwsProperties(
        String region,
        String endpoint,
        String presignEndpoint,
        String ingestBucket,
        String processedBucket,
        String documentsTable,
        Duration presignDuration) {
}
