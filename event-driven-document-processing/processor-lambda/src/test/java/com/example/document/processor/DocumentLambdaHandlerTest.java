package com.example.document.processor;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3BucketEntity;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3EventNotificationRecord;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3ObjectEntity;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3Entity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentLambdaHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    private DocumentProcessor processor;
    private DocumentStateStore stateStore;
    private DocumentLambdaHandler handler;

    @BeforeEach
    void setUp() {
        processor = mock(DocumentProcessor.class);
        stateStore = mock(DocumentStateStore.class);
        handler = new DocumentLambdaHandler(
                processor,
                stateStore,
                "ingest",
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void claimsProcessesAndCompletesPendingDocument() throws Exception {
        final ProcessingResult result = new ProcessingResult(
                "processed/document-1/invoice.pdf",
                null,
                Map.of("pageCount", "2"));
        when(stateStore.findState("document-1")).thenReturn(Optional.of(
                new DocumentStateStore.DocumentState(DocumentStatus.PENDING, "application/pdf", null)));
        when(stateStore.claim("document-1", NOW)).thenReturn(true);
        when(processor.process("ingest", "uploads/document-1/invoice.pdf",
                "document-1", "application/pdf")).thenReturn(result);

        handler.processRecord(record("uploads/document-1/invoice.pdf"), context());

        verify(stateStore).complete("document-1", result, NOW);
        verify(stateStore, never()).fail(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void completedDuplicateIsIgnored() throws Exception {
        when(stateStore.findState("document-1")).thenReturn(Optional.of(
                new DocumentStateStore.DocumentState(DocumentStatus.COMPLETED, "image/png", null)));

        handler.processRecord(record("uploads/document-1/image.png"), context());

        verify(stateStore, never()).claim(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
        verify(processor, never()).process(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void failedDeliveryPersistsStateAndRethrowsForDlq() throws Exception {
        when(stateStore.findState("document-1")).thenReturn(Optional.of(
                new DocumentStateStore.DocumentState(DocumentStatus.PENDING, "image/jpeg", null)));
        when(stateStore.claim("document-1", NOW)).thenReturn(true);
        when(processor.process("ingest", "uploads/document-1/photo.jpg",
                "document-1", "image/jpeg")).thenThrow(new IllegalArgumentException("invalid image"));

        assertThatThrownBy(() -> handler.processRecord(
                record("uploads/document-1/photo.jpg"), context()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("document-1");

        verify(stateStore).fail("document-1", "invalid image", NOW);
    }

    @Test
    void previousFailureIsRethrownWithoutDuplicateProcessing() {
        when(stateStore.findState("document-1")).thenReturn(Optional.of(
                new DocumentStateStore.DocumentState(
                        DocumentStatus.FAILED, "application/pdf", "invalid PDF")));

        assertThatThrownBy(() -> handler.processRecord(
                record("uploads/document-1/document.pdf"), context()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid PDF");
        verify(stateStore, never()).claim(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    private static Context context() {
        final Context context = mock(Context.class);
        when(context.getAwsRequestId()).thenReturn("request-123");
        when(context.getLogger()).thenReturn(mock(LambdaLogger.class));
        return context;
    }

    private static S3EventNotificationRecord record(final String key) {
        final S3BucketEntity bucket = new S3BucketEntity("ingest", null, "floci");
        final S3ObjectEntity object = new S3ObjectEntity(key, 1L, "etag", "version", "sequencer");
        final S3Entity entity = new S3Entity("configuration", bucket, object, "1.0");
        return new S3EventNotificationRecord(
                "us-east-1",
                "ObjectCreated:Put",
                "aws:s3",
                "2026-12-20T12:00:00Z",
                "2.1",
                null,
                null,
                entity,
                null);
    }
}
