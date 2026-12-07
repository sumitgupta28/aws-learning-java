package com.example.upload.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

@ConfigurationProperties("app")
public record AppProperties(S3 s3, Chunk chunk) {

    /**
     * @param bucket         target bucket for all uploads
     * @param endpoint       optional endpoint override (Floci / LocalStack); blank means real AWS
     * @param region         AWS region
     * @param accessKey      static access key (used only when endpoint is set)
     * @param secretKey      static secret key (used only when endpoint is set)
     * @param presignExpiry  validity of pre-signed PUT URLs
     * @param initBucket     create bucket + CORS on startup if missing
     * @param corsOrigins    origins allowed to PUT directly to the bucket
     */
    public record S3(String bucket,
                     String endpoint,
                     String region,
                     String accessKey,
                     String secretKey,
                     Duration presignExpiry,
                     boolean initBucket,
                     List<String> corsOrigins) {
    }

    /**
     * @param tempDir directory where chunks are staged before assembly
     */
    public record Chunk(Path tempDir) {
    }
}
