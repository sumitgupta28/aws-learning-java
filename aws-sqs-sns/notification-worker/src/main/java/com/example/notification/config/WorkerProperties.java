package com.example.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record WorkerProperties(Aws aws, Sqs sqs, Sns sns) {

    /** {@code endpointUrl} blank = real AWS; non-blank = Floci (or another emulator). */
    public record Aws(String endpointUrl, String region) {
        public boolean useLocalEndpoint() {
            return endpointUrl != null && !endpointUrl.isBlank();
        }
    }

    /** Must match {@code messaging.tf}. {@code queueUrl} wins over {@code queueName} when set. */
    public record Sqs(String queueName, String queueUrl, int waitTimeSeconds, int maxMessages) {
    }

    public record Sns(String topicArn) {
    }
}
