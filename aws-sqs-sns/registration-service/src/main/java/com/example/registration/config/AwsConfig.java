package com.example.registration.config;

import java.net.URI;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.SqsClientBuilder;

/**
 * Floci vs. AWS toggle: with {@code AWS_ENDPOINT_URL} set, the client talks to that endpoint with dummy
 * credentials; without it, the default credential chain (ECS task role in Fargate) is used.
 */
@Slf4j
@Configuration
public class AwsConfig {

    @Bean(destroyMethod = "close")
    public SqsClient sqsClient(AppProperties properties) {
        AppProperties.Aws aws = properties.aws();
        SqsClientBuilder builder = SqsClient.builder().region(Region.of(aws.region()));
        if (aws.useLocalEndpoint()) {
            log.info("SQS client uses local endpoint {}", aws.endpointUrl());
            builder.endpointOverride(URI.create(aws.endpointUrl()))
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
        } else {
            builder.credentialsProvider(DefaultCredentialsProvider.builder().build());
        }
        return builder.build();
    }
}
