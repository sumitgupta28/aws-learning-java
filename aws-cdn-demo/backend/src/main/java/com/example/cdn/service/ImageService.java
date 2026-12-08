package com.example.cdn.service;

import com.example.cdn.dto.ApiDtos;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** Generates presigned uploads and maintains registered CDN image records. */
@Slf4j
@Service
public class ImageService {
    private final S3Presigner presigner;
    private final S3Client s3Client;
    private final String bucket;
    private final String cdnBaseUrl;
    private final CopyOnWriteArrayList<ApiDtos.ImageRecord> images = new CopyOnWriteArrayList<>();

    /**
     * Creates an image service with presigner and CDN configuration.
     * @param presigner configured S3 presigner
     * @param bucket S3 bucket name
     * @param cdnBaseUrl base URL used for public CDN-style links
     */
    public ImageService(S3Presigner presigner,
                        S3Client s3Client,
                        @Value("${app.s3.bucket}") String bucket,
                        @Value("${app.cdn.base-url}") String cdnBaseUrl) {
        this.presigner = presigner;
        this.s3Client = s3Client;
        this.bucket = bucket;
        this.cdnBaseUrl = trimTrailingSlash(cdnBaseUrl);
    }

    /**
     * Creates a five-minute PUT presigned URL for a unique S3 object key.
     * @param request source filename and content type
     * @return upload URL and generated key
     */
    public ApiDtos.PresignedUploadResponse createPresignedUpload(ApiDtos.PresignedUploadRequest request) {
        String extension = resolveExtension(request.filename(), request.contentType());
        String key = "uploads/" + UUID.randomUUID() + extension;

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(request.contentType())
                .cacheControl("public, max-age=31536000, immutable")
                .build();

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(5))
                .putObjectRequest(putObjectRequest)
                .build();

        String uploadUrl = presigner.presignPutObject(presignRequest).url().toString();
        log.info("Generated presigned upload key={} bucket={} expiresIn=5m", key, bucket);
        return new ApiDtos.PresignedUploadResponse(uploadUrl, key);
    }

    /**
     * Registers an uploaded object and returns its public CDN URL.
     * @param request key and display title
     * @return saved image record
     */
    public ApiDtos.ImageRecord registerImage(ApiDtos.RegisterImageRequest request) {
        if (!request.key().startsWith("uploads/")) {
            throw new IllegalArgumentException("Only uploaded S3 keys under uploads/ can be registered");
        }
        try {
            s3Client.headObject(HeadObjectRequest.builder().bucket(bucket).key(request.key()).build());
        } catch (S3Exception e) {
            throw new IllegalArgumentException("Uploaded object does not exist in S3: " + request.key(), e);
        }

        String cdnUrl = cdnBaseUrl + "/" + request.key();
        ApiDtos.ImageRecord record = new ApiDtos.ImageRecord(UUID.randomUUID().toString(),
                request.title(), request.key(), cdnUrl);
        images.add(record);
        log.info("Registered image id={} key={} cdnUrl={}", record.id(), record.key(), record.cdnUrl());
        return record;
    }

    /**
     * Returns an immutable snapshot of all registered image records.
     * @return all registered images
     */
    public List<ApiDtos.ImageRecord> findAll() {
        return List.copyOf(images);
    }

    private String resolveExtension(String filename, String contentType) {
        int dot = filename.lastIndexOf('.');
        if (dot >= 0 && dot < filename.length() - 1) {
            String extension = filename.substring(dot).toLowerCase().replaceAll("[^a-z0-9.]", "");
            if (!extension.isEmpty()) {
                return extension;
            }
        }
        return switch (contentType.toLowerCase()) {
            case "image/jpeg" -> ".jpg";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            default -> ".png";
        };
    }

    private String trimTrailingSlash(String value) {
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }
}
