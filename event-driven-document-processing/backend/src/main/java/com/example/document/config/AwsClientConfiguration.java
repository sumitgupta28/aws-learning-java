package com.example.document.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

/**
 * Configures AWS SDK clients for Floci and real AWS endpoints.
 */
@Configuration
public class AwsClientConfiguration {

    /**
     * Creates the S3 data-plane client.
     *
     * @param properties AWS resource configuration
     * @return configured S3 client
     */
    @Bean
    public S3Client s3Client(final AwsProperties properties) {
        final var builder = S3Client.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(DefaultCredentialsProvider.create());
        if (hasText(properties.endpoint())) {
            builder.endpointOverride(URI.create(properties.endpoint()))
                    .serviceConfiguration(S3Configuration.builder()
                            .pathStyleAccessEnabled(true)
                            .build());
        }
        return builder.build();
    }

    /**
     * Creates the presigner using the browser-accessible endpoint when configured.
     *
     * @param properties AWS resource configuration
     * @return configured S3 presigner
     */
    @Bean
    public S3Presigner s3Presigner(final AwsProperties properties) {
        final var builder = S3Presigner.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(DefaultCredentialsProvider.create());
        final String presignEndpoint = hasText(properties.presignEndpoint())
                ? properties.presignEndpoint()
                : properties.endpoint();
        if (hasText(presignEndpoint)) {
            builder.endpointOverride(URI.create(presignEndpoint))
                    .serviceConfiguration(S3Configuration.builder()
                            .pathStyleAccessEnabled(true)
                            .build());
        }
        return builder.build();
    }

    /**
     * Creates the DynamoDB data-plane client.
     *
     * @param properties AWS resource configuration
     * @return configured DynamoDB client
     */
    @Bean
    public DynamoDbClient dynamoDbClient(final AwsProperties properties) {
        final var builder = DynamoDbClient.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(DefaultCredentialsProvider.create());
        if (hasText(properties.endpoint())) {
            builder.endpointOverride(URI.create(properties.endpoint()));
        }
        return builder.build();
    }

    /**
     * Creates the enhanced DynamoDB client used by repositories.
     *
     * @param dynamoDbClient low-level DynamoDB client
     * @return enhanced client
     */
    @Bean
    public DynamoDbEnhancedClient dynamoDbEnhancedClient(final DynamoDbClient dynamoDbClient) {
        return DynamoDbEnhancedClient.builder().dynamoDbClient(dynamoDbClient).build();
    }

    private static boolean hasText(final String value) {
        return value != null && !value.isBlank();
    }
}
