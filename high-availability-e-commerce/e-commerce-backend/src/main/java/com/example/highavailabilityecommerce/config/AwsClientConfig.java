package com.example.highavailabilityecommerce.config;

import java.net.URI;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

/**
 * Creates AWS clients for the active environment.
 */
@Configuration
@EnableConfigurationProperties(AwsProperties.class)
public class AwsClientConfig {

    /**
     * Creates the DynamoDB client using an optional local endpoint.
     *
     * @param properties AWS resource settings
     * @param credentialsProvider credentials resolved by the AWS SDK
     * @return configured client
     */
    @Bean
    public DynamoDbClient dynamoDbClient(
            final AwsProperties properties,
            final AwsCredentialsProvider credentialsProvider
    ) {
        final var builder = DynamoDbClient.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(credentialsProvider);

        if (properties.endpoint() != null && !properties.endpoint().isBlank()) {
            builder.endpointOverride(URI.create(properties.endpoint()));
        }

        return builder.build();
    }

    /**
     * Uses the standard AWS credential provider chain.
     *
     * @return AWS credentials provider
     */
    @Bean
    public AwsCredentialsProvider awsCredentialsProvider() {
        return DefaultCredentialsProvider.builder().build();
    }
}

