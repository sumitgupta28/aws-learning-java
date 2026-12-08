package com.example.cdn.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

/** Configures AWS SDK S3 clients for Floci or configurable AWS endpoints. */
@Configuration
public class AwsConfig {

    /**
     * Creates the S3 client with path-style access for local or explicit endpoint use.
     * @param endpoint AWS endpoint override
     * @return configured S3 client
     */
    @Bean
    public S3Client s3Client(@Value("${app.s3.endpoint:}") String endpoint) {
        boolean localEndpoint = endpoint != null && !endpoint.isBlank();
        S3Configuration s3Configuration = S3Configuration.builder()
                .pathStyleAccessEnabled(localEndpoint)
                .build();

        var builder = S3Client.builder()
                .region(Region.US_EAST_1)
                .credentialsProvider(localEndpoint
                        ? StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"))
                        : DefaultCredentialsProvider.create())
                .serviceConfiguration(s3Configuration);

        if (localEndpoint) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    /**
     * Creates the S3 presigner using the same endpoint and path-style settings as S3Client.
     * @param endpoint AWS endpoint override
     * @return configured S3 presigner
     */
    @Bean
    public S3Presigner s3Presigner(@Value("${app.s3.endpoint:}") String endpoint) {
        boolean localEndpoint = endpoint != null && !endpoint.isBlank();
        S3Configuration s3Configuration = S3Configuration.builder()
                .pathStyleAccessEnabled(localEndpoint)
                .build();

        var builder = S3Presigner.builder()
                .region(Region.US_EAST_1)
                .credentialsProvider(localEndpoint
                        ? StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"))
                        : DefaultCredentialsProvider.create())
                .serviceConfiguration(s3Configuration);

        if (localEndpoint) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }
}
