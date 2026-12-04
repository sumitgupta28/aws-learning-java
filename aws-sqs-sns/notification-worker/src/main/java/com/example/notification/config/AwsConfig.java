package com.example.notification.config;

import java.net.URI;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.SnsClientBuilder;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.SqsClientBuilder;

/**
 * Floci vs. AWS toggle: with {@code AWS_ENDPOINT_URL} set, clients talk to that endpoint with dummy credentials;
 * without it, the default credential chain (ECS task role in Fargate) is used.
 */
@Slf4j
@Configuration
public class AwsConfig {

    @Bean(destroyMethod = "close")
    public SqsClient sqsClient(WorkerProperties properties) {
        WorkerProperties.Aws aws = properties.aws();
        SqsClientBuilder builder = SqsClient.builder()
                .region(Region.of(aws.region()))
                .credentialsProvider(credentials(aws));
        if (aws.useLocalEndpoint()) {
            log.info("SQS client uses local endpoint {}", aws.endpointUrl());
            builder.endpointOverride(URI.create(aws.endpointUrl()));
        }
        return builder.build();
    }

    @Bean(destroyMethod = "close")
    public SnsClient snsClient(WorkerProperties properties) {
        WorkerProperties.Aws aws = properties.aws();
        SnsClientBuilder builder = SnsClient.builder()
                .region(Region.of(aws.region()))
                .credentialsProvider(credentials(aws));
        if (aws.useLocalEndpoint()) {
            log.info("SNS client uses local endpoint {}", aws.endpointUrl());
            builder.endpointOverride(URI.create(aws.endpointUrl()));
        }
        return builder.build();
    }

    private static AwsCredentialsProvider credentials(WorkerProperties.Aws aws) {
        return aws.useLocalEndpoint()
                ? StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"))
                : DefaultCredentialsProvider.builder().build();
    }
}
