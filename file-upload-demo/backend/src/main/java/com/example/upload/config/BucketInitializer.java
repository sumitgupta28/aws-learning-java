package com.example.upload.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CORSRule;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

/**
 * Creates the bucket (and a CORS rule allowing the browser to PUT to pre-signed URLs)
 * when it does not exist yet. Intended for local emulators such as Floci.
 */
@Component
@Slf4j
public class BucketInitializer implements ApplicationRunner {

    private final S3Client s3;
    private final AppProperties.S3 props;

    public BucketInitializer(S3Client s3, AppProperties appProperties) {
        this.s3 = s3;
        this.props = appProperties.s3();
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.initBucket()) {
            return;
        }
        String bucket = props.bucket();
        try {
            s3.headBucket(b -> b.bucket(bucket));
            log.info("Bucket '{}' already exists", bucket);
        } catch (NoSuchBucketException e) {
            s3.createBucket(b -> b.bucket(bucket));
            log.info("Created bucket '{}'", bucket);
        }
        try {
            CORSRule rule = CORSRule.builder()
                    .allowedOrigins(props.corsOrigins())
                    .allowedMethods("PUT", "GET", "HEAD")
                    .allowedHeaders("*")
                    .exposeHeaders("ETag")
                    .maxAgeSeconds(3000)
                    .build();
            s3.putBucketCors(b -> b.bucket(bucket).corsConfiguration(c -> c.corsRules(rule)));
            log.info("Applied CORS rule to bucket '{}' for origins {}", bucket, props.corsOrigins());
        } catch (SdkException e) {
            log.warn("Could not apply CORS to bucket '{}': {}", bucket, e.getMessage());
        }
    }
}
