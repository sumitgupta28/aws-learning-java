package com.example.registration.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Aws aws, Sqs sqs, Cors cors) {

    /** {@code endpointUrl} blank = real AWS; non-blank = Floci (or another emulator). */
    public record Aws(String endpointUrl, String region) {
        public boolean useLocalEndpoint() {
            return endpointUrl != null && !endpointUrl.isBlank();
        }
    }

    /** Must match {@code messaging.tf}. {@code queueUrl} wins over {@code queueName} when set. */
    public record Sqs(String queueName, String queueUrl) {
    }

    public record Cors(List<String> allowedOrigins) {
    }
}
