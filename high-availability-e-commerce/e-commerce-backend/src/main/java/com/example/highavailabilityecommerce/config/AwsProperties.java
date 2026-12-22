package com.example.highavailabilityecommerce.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration used to locate local or AWS-managed data stores.
 *
 * @param endpoint optional AWS-compatible endpoint
 * @param region AWS region
 * @param cartsTable DynamoDB cart table
 * @param idempotencyTable DynamoDB order idempotency table
 */
@ConfigurationProperties(prefix = "app.aws")
public record AwsProperties(
        String endpoint,
        String region,
        String cartsTable,
        String idempotencyTable
) {
}

