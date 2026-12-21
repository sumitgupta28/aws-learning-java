package com.example.document.document.service;

import com.example.document.config.AwsProperties;
import com.example.document.document.domain.DocumentRecord;
import com.example.document.document.domain.DocumentStatus;
import com.example.document.document.dto.UploadUrlRequest;
import com.example.document.document.exception.DocumentNotFoundException;
import com.example.document.document.exception.InvalidDocumentException;
import com.example.document.document.mapper.DocumentMapper;
import com.example.document.document.repository.DocumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    @Mock private DocumentRepository repository;
    @Mock private S3Client s3Client;
    @Mock private S3Presigner presigner;

    private DocumentService service;

    @BeforeEach
    void setUp() {
        final AwsProperties properties = new AwsProperties(
                "us-east-1",
                "http://localhost:4566",
                "http://localhost:4566",
                "ingest",
                "processed",
                "documents",
                Duration.ofMinutes(15));
        service = new DocumentService(
                repository,
                new DocumentMapper(),
                s3Client,
                presigner,
                properties,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createsPendingRecordAndPresignedUpload() throws Exception {
        final var presigned = org.mockito.Mockito.mock(PresignedPutObjectRequest.class);
        when(presigned.url()).thenReturn(URI.create("http://localhost:4566/ingest/signed").toURL());
        when(presigner.presignPutObject(any(PutObjectPresignRequest.class))).thenReturn(presigned);

        final var response = service.createUploadUrl(
                new UploadUrlRequest("invoice final.pdf", "application/pdf", 1024L));

        final ArgumentCaptor<DocumentRecord> record = ArgumentCaptor.forClass(DocumentRecord.class);
        verify(repository).save(record.capture());
        assertThat(response.documentId()).isNotBlank();
        assertThat(response.objectKey()).isEqualTo(
                "uploads/" + response.documentId() + "/invoice_final.pdf");
        assertThat(response.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        assertThat(record.getValue().getStatus()).isEqualTo(DocumentStatus.PENDING);
        assertThat(record.getValue().getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void rejectsUnsupportedContentType() {
        assertThatThrownBy(() -> service.createUploadUrl(
                new UploadUrlRequest("archive.zip", "application/zip", 100L)))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("Supported content types");
    }

    @Test
    void rejectsOversizedFile() {
        assertThatThrownBy(() -> service.createUploadUrl(
                new UploadUrlRequest("large.pdf", "application/pdf", 26L * 1024L * 1024L)))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("25 MB");
    }

    @Test
    void returnsDocumentsNewestFirst() {
        when(repository.findAll()).thenReturn(List.of(
                document("older", NOW.minusSeconds(10)),
                document("newer", NOW)));

        assertThat(service.findAll())
                .extracting(com.example.document.document.dto.DocumentResponse::documentId)
                .containsExactly("newer", "older");
    }

    @Test
    void detailsIncludeAvailablePresignedUrls() throws Exception {
        final DocumentRecord document = document("document-1", NOW).toBuilder()
                .processedKey("processed/document-1.pdf")
                .build();
        when(repository.findById("document-1")).thenReturn(Optional.of(document));
        final var presigned = org.mockito.Mockito.mock(PresignedGetObjectRequest.class);
        when(presigned.url()).thenReturn(
                URI.create("http://localhost:4566/signed-original").toURL(),
                URI.create("http://localhost:4566/signed-processed").toURL());
        when(presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(presigned);

        final var detail = service.findById("document-1");

        assertThat(detail.originalUrl()).contains("signed");
        assertThat(detail.processedUrl()).contains("signed");
        assertThat(detail.thumbnailUrl()).isNull();
    }

    @Test
    void deleteRemovesKnownObjectsAndRecord() {
        when(repository.findById("document-1")).thenReturn(Optional.of(document("document-1", NOW).toBuilder()
                .processedKey("processed/document-1.pdf")
                .thumbnailKey("thumbnails/document-1.png")
                .build()));

        service.delete("document-1");

        final ArgumentCaptor<DeleteObjectRequest> request =
                ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3Client, org.mockito.Mockito.times(3)).deleteObject(request.capture());
        assertThat(request.getAllValues()).extracting(DeleteObjectRequest::bucket)
                .containsExactly("ingest", "processed", "processed");
        verify(repository).deleteById("document-1");
    }

    @Test
    void missingDocumentIsRejected() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById("missing"))
                .isInstanceOf(DocumentNotFoundException.class);
    }

    private static DocumentRecord document(final String id, final Instant createdAt) {
        return DocumentRecord.builder()
                .documentId(id)
                .fileName(id + ".pdf")
                .contentType("application/pdf")
                .sizeBytes(100L)
                .ingestKey("uploads/" + id)
                .status(DocumentStatus.COMPLETED)
                .createdAt(createdAt)
                .updatedAt(createdAt)
                .build();
    }
}
