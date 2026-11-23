package com.example.upload.presigned;

import java.time.Instant;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.upload.storage.ObjectKeys;
import com.example.upload.storage.S3StorageService;
import com.example.upload.storage.UploadMethod;
import com.example.upload.storage.UploadResult;
import com.example.upload.web.InvalidUploadException;
import com.example.upload.web.UploadNotFoundException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

@RestController
@RequestMapping("/api/uploads/presigned")
@Slf4j
public class PresignedUrlController {

    public record PresignRequest(@NotBlank String fileName, String contentType) {
    }

    public record PresignResponse(String uploadUrl, String key, String contentType, Instant expiresAt) {
    }

    public record ConfirmRequest(@NotBlank String key) {
    }

    private final S3StorageService storage;

    public PresignedUrlController(S3StorageService storage) {
        this.storage = storage;
    }

    /** Step 1: client asks for a URL it can PUT the file to directly. */
    @PostMapping
    public PresignResponse presign(@Valid @RequestBody PresignRequest request) {
        String key = ObjectKeys.forUpload(UploadMethod.PRESIGNED, request.fileName());
        String contentType = (request.contentType() == null || request.contentType().isBlank())
                ? "application/octet-stream" : request.contentType();

        String url = storage.presignPut(key, contentType).toString();
        // The query string holds the signature: anyone with the full URL can upload until it expires, so don't log it.
        log.debug("Presigned PUT for key={} request={} url={}", key, request, url.split("\\?", 2)[0]);

        return new PresignResponse(url, key, contentType, Instant.now().plus(storage.presignExpiry()));
    }

    /** Step 3: after the browser's PUT succeeds, verify the object actually landed in S3. */
    @PostMapping("/confirm")
    public UploadResult confirm(@Valid @RequestBody ConfirmRequest request) {
        if (!request.key().startsWith(UploadMethod.PRESIGNED.prefix() + "/")) {
            throw new InvalidUploadException("Key is not a pre-signed upload key");
        }
        long size = storage.sizeOf(request.key())
                .orElseThrow(() -> new UploadNotFoundException("Object not found: " + request.key()));
        log.info("Presigned upload confirmed: key={} size={}", request.key(), size);
        return new UploadResult(request.key(), size, UploadMethod.PRESIGNED);
    }
}
