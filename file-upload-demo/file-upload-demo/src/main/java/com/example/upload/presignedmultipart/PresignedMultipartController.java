package com.example.upload.presignedmultipart;

import lombok.extern.slf4j.Slf4j;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.upload.storage.ObjectKeys;
import com.example.upload.storage.S3StorageService;
import com.example.upload.storage.UploadMethod;
import com.example.upload.storage.UploadResult;
import com.example.upload.web.InvalidUploadException;
import com.example.upload.web.UploadNotFoundException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import software.amazon.awssdk.services.s3.model.CompletedPart;

/**
 * Option 4: S3 native multipart upload with one pre-signed URL per part.
 * init (server creates the multipart upload and signs a URL per part) -> browser PUTs each part
 * straight to S3 and collects the ETags -> complete (server stitches the parts into one object).
 * Bytes never pass through the backend, and no single request carries more than one part.
 */
@RestController
@RequestMapping("/api/uploads/presigned-multipart")
@Slf4j
public class PresignedMultipartController {

    static final long MB = 1024L * 1024L;
    /** S3 minimum part size (every part except the last). 10 MB keeps the part count low. */
    static final long MIN_PART_SIZE = 10 * MB;
    /** S3 maximum part size. */
    static final long MAX_PART_SIZE = 5L * 1024 * MB;
    /** S3 maximum number of parts per upload. */
    static final int MAX_PARTS = 10_000;
    /** S3 maximum object size (5 TiB). */
    static final long MAX_OBJECT_SIZE = 5L * 1024 * 1024 * MB;

    public record InitRequest(@NotBlank String fileName, String contentType, @NotNull @Min(0) Long fileSize) {
    }

    public record PartUrl(int partNumber, String url) {
    }

    public record InitResponse(String uploadId, String key, String contentType, long partSize, List<PartUrl> parts,
            Instant expiresAt) {
    }

    public record CompletedPartDto(@Min(1) int partNumber, @NotBlank String eTag) {
    }

    public record CompleteRequest(@NotBlank String key, @NotBlank String uploadId,
            @NotEmpty List<@Valid CompletedPartDto> parts) {
    }

    public record AbortRequest(@NotBlank String key, @NotBlank String uploadId) {
    }

    private final S3StorageService storage;

    public PresignedMultipartController(S3StorageService storage) {
        this.storage = storage;
    }

    /** Step 1: create the multipart upload and hand the browser one pre-signed URL per part. */
    @PostMapping("/init")
    public InitResponse init(@Valid @RequestBody InitRequest request) {
        long fileSize = request.fileSize();
        if (fileSize > MAX_OBJECT_SIZE) {
            throw new InvalidUploadException("File exceeds the S3 maximum object size of 5 TiB");
        }
        long partSize = partSizeFor(fileSize);
        int partCount = partCountFor(fileSize, partSize);

        String key = ObjectKeys.forUpload(UploadMethod.PRESIGNED_MULTIPART, request.fileName());
        String contentType = (request.contentType() == null || request.contentType().isBlank())
                ? "application/octet-stream" : request.contentType();
        String uploadId = storage.createMultipartUpload(key, contentType);
        log.info("Presigned multipart started: key={} uploadId={} fileSize={} partSize={} parts={}",
                key, uploadId, fileSize, partSize, partCount);

        List<PartUrl> parts = IntStream.rangeClosed(1, partCount)
                .mapToObj(n -> new PartUrl(n, storage.presignUploadPart(key, uploadId, n).toString()))
                .toList();
        return new InitResponse(uploadId, key, contentType, partSize, parts,
                Instant.now().plus(storage.presignExpiry()));
    }

    /** Step 3: after every part PUT succeeded, combine the parts into the final object. */
    @PostMapping("/complete")
    public UploadResult complete(@Valid @RequestBody CompleteRequest request) {
        requireOwnKey(request.key());
        List<CompletedPart> parts = request.parts().stream()
                .sorted(Comparator.comparingInt(CompletedPartDto::partNumber))
                .map(p -> CompletedPart.builder().partNumber(p.partNumber()).eTag(p.eTag()).build())
                .toList();
        log.debug("Completing multipart key={} uploadId={} with {} parts", request.key(), request.uploadId(), parts.size());
        storage.completeMultipartUpload(request.key(), request.uploadId(), parts);
        long size = storage.sizeOf(request.key())
                .orElseThrow(() -> new UploadNotFoundException("Object not found: " + request.key()));
        log.info("Presigned multipart completed: key={} size={} parts={}", request.key(), size, parts.size());
        return new UploadResult(request.key(), size, UploadMethod.PRESIGNED_MULTIPART);
    }

    /** Called by the browser when a part fails for good, so S3 does not keep (and bill for) orphaned parts. */
    @PostMapping("/abort")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void abort(@Valid @RequestBody AbortRequest request) {
        requireOwnKey(request.key());
        log.warn("Presigned multipart aborted by client: key={} uploadId={}", request.key(), request.uploadId());
        storage.abortMultipartUpload(request.key(), request.uploadId());
    }

    /** Smallest part size (whole MB, at least 10 MB) that keeps the upload within 10,000 parts. */
    static long partSizeFor(long fileSize) {
        long needed = (fileSize + MAX_PARTS - 1) / MAX_PARTS;
        long roundedToMb = ((needed + MB - 1) / MB) * MB;
        return Math.min(MAX_PART_SIZE, Math.max(MIN_PART_SIZE, roundedToMb));
    }

    /** A 0-byte file still needs one (empty) part. */
    static int partCountFor(long fileSize, long partSize) {
        return (int) Math.max(1, (fileSize + partSize - 1) / partSize);
    }

    private static void requireOwnKey(String key) {
        if (!key.startsWith(UploadMethod.PRESIGNED_MULTIPART.prefix() + "/")) {
            throw new InvalidUploadException("Key is not a pre-signed multipart upload key");
        }
    }
}
