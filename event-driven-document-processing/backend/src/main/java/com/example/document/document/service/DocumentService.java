package com.example.document.document.service;

import com.example.document.config.AwsProperties;
import com.example.document.document.domain.DocumentRecord;
import com.example.document.document.domain.DocumentStatus;
import com.example.document.document.dto.DocumentDetailResponse;
import com.example.document.document.dto.DocumentResponse;
import com.example.document.document.dto.UploadUrlRequest;
import com.example.document.document.dto.UploadUrlResponse;
import com.example.document.document.exception.DocumentNotFoundException;
import com.example.document.document.exception.InvalidDocumentException;
import com.example.document.document.mapper.DocumentMapper;
import com.example.document.document.repository.DocumentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Coordinates direct uploads and DynamoDB document lifecycle operations.
 */
@Slf4j
@Service
public class DocumentService {

    private static final Set<String> ALLOWED_CONTENT_TYPES =
            Set.of("image/png", "image/jpeg", "application/pdf");
    private static final long MAX_FILE_SIZE_BYTES = 25L * 1024L * 1024L;

    private final DocumentRepository repository;
    private final DocumentMapper mapper;
    private final S3Client s3Client;
    private final S3Presigner presigner;
    private final AwsProperties properties;
    private final Clock clock;

    /**
     * Creates the service with its AWS and persistence dependencies.
     *
     * @param repository document repository
     * @param mapper response mapper
     * @param s3Client S3 data-plane client
     * @param presigner S3 URL signer
     * @param properties AWS resource settings
     * @param clock application clock
     */
    public DocumentService(
            final DocumentRepository repository,
            final DocumentMapper mapper,
            final S3Client s3Client,
            final S3Presigner presigner,
            final AwsProperties properties,
            final Clock clock) {
        this.repository = repository;
        this.mapper = mapper;
        this.s3Client = s3Client;
        this.presigner = presigner;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Creates a pending record and a presigned S3 PUT URL.
     *
     * @param request validated file metadata
     * @return upload details
     */
    public UploadUrlResponse createUploadUrl(final UploadUrlRequest request) {
        validateUpload(request);
        final Instant now = clock.instant();
        final String contentType = request.contentType().trim().toLowerCase();
        final String documentId = UUID.randomUUID().toString();
        final String objectKey = "uploads/" + documentId + "/" + safeFileName(request.fileName());
        final var putRequest = PutObjectRequest.builder()
                .bucket(properties.ingestBucket())
                .key(objectKey)
                .contentType(contentType)
                .contentLength(request.sizeBytes())
                .build();
        final var presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(properties.presignDuration())
                .putObjectRequest(putRequest)
                .build();
        final var presigned = presigner.presignPutObject(presignRequest);

        repository.save(DocumentRecord.builder()
                .documentId(documentId)
                .fileName(request.fileName().trim())
                .contentType(contentType)
                .sizeBytes(request.sizeBytes())
                .ingestKey(objectKey)
                .status(DocumentStatus.PENDING)
                .createdAt(now)
                .updatedAt(now)
                .build());
        log.info("Created pending document upload; documentId={}", documentId);
        return new UploadUrlResponse(documentId, objectKey, presigned.url().toString(),
                now.plus(properties.presignDuration()));
    }

    /**
     * Lists documents newest first.
     *
     * @return document status records
     */
    public List<DocumentResponse> findAll() {
        return repository.findAll().stream()
                .sorted(Comparator.comparing(DocumentRecord::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(mapper::toResponse)
                .toList();
    }

    /**
     * Finds one document and creates temporary download URLs for its stored objects.
     *
     * @param documentId document identifier
     * @return detailed document response
     */
    public DocumentDetailResponse findById(final String documentId) {
        final DocumentRecord document = requireDocument(documentId);
        return new DocumentDetailResponse(
                mapper.toResponse(document),
                presignGet(properties.ingestBucket(), document.getIngestKey()),
                presignGet(properties.processedBucket(), document.getProcessedKey()),
                presignGet(properties.processedBucket(), document.getThumbnailKey()));
    }

    /**
     * Deletes a document record and every associated S3 object.
     *
     * @param documentId document identifier
     */
    public void delete(final String documentId) {
        final DocumentRecord document = requireDocument(documentId);
        deleteObject(properties.ingestBucket(), document.getIngestKey());
        deleteObject(properties.processedBucket(), document.getProcessedKey());
        deleteObject(properties.processedBucket(), document.getThumbnailKey());
        repository.deleteById(documentId);
        log.info("Deleted document and associated objects; documentId={}", documentId);
    }

    private void validateUpload(final UploadUrlRequest request) {
        final String contentType = request.contentType().trim().toLowerCase();
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new InvalidDocumentException("Supported content types are image/png, image/jpeg, and application/pdf");
        }
        if (request.sizeBytes() > MAX_FILE_SIZE_BYTES) {
            throw new InvalidDocumentException("File size must not exceed 25 MB");
        }
    }

    private DocumentRecord requireDocument(final String documentId) {
        return repository.findById(documentId)
                .orElseThrow(() -> new DocumentNotFoundException(documentId));
    }

    private String presignGet(final String bucket, final String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        final var request = GetObjectPresignRequest.builder()
                .signatureDuration(properties.presignDuration())
                .getObjectRequest(GetObjectRequest.builder().bucket(bucket).key(key).build())
                .build();
        return presigner.presignGetObject(request).url().toString();
    }

    private void deleteObject(final String bucket, final String key) {
        if (key != null && !key.isBlank()) {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
        }
    }

    private static String safeFileName(final String fileName) {
        final String baseName = fileName.trim().replaceAll("[^A-Za-z0-9._-]", "_");
        if (baseName.isBlank() || ".".equals(baseName) || "..".equals(baseName)) {
            throw new InvalidDocumentException("File name must contain letters, numbers, dots, underscores, or hyphens");
        }
        return baseName.length() > 180 ? baseName.substring(baseName.length() - 180) : baseName;
    }
}
