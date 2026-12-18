package com.example.document.phase0;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3BucketEntity;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3EventNotificationRecord;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3ObjectEntity;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3Entity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

import java.time.Instant;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProbeHandlerTest {

    @Test
    void writesCompletedMarkerForRegularObject() {
        DynamoDbClient client = mock(DynamoDbClient.class);
        ProbeHandler handler = handler(client);
        Context context = context();

        handler.processRecord(record("probe/image.png"), context);

        PutItemRequest request = capturedPut(client);
        assertEquals("edp-phase0-probe-table", request.tableName());
        assertEquals("COMPLETED", request.item().get("status").s());
        assertEquals("probe/image.png", request.item().get("objectKey").s());
    }

    @Test
    void writesFailedMarkerThenThrowsForForcedFailure() {
        DynamoDbClient client = mock(DynamoDbClient.class);
        ProbeHandler handler = handler(client);

        assertThrows(
                IllegalStateException.class,
                () -> handler.processRecord(record("fail/broken.pdf"), context()));

        assertEquals("FAILED", capturedPut(client).item().get("status").s());
    }

    private static ProbeHandler handler(DynamoDbClient client) {
        return new ProbeHandler(client, "edp-phase0-probe-table", () -> Instant.parse("2026-01-02T03:04:05Z"));
    }

    private static Context context() {
        Context context = mock(Context.class);
        when(context.getAwsRequestId()).thenReturn("request-123");
        when(context.getLogger()).thenReturn(mock(LambdaLogger.class));
        return context;
    }

    private static S3EventNotificationRecord record(String key) {
        S3BucketEntity bucket = new S3BucketEntity("edp-phase0-ingest", null, "floci");
        S3ObjectEntity object = new S3ObjectEntity(key, 1L, "etag", "version", "sequencer");
        S3Entity entity = new S3Entity("configuration", bucket, object, "1.0");
        return new S3EventNotificationRecord(
                "us-east-1",
                "ObjectCreated:Put",
                "aws:s3",
                "2026-01-02T03:04:05Z",
                "2.1",
                null,
                null,
                entity,
                null);
    }

    @SuppressWarnings("unchecked")
    private static PutItemRequest capturedPut(DynamoDbClient client) {
        ArgumentCaptor<Consumer<PutItemRequest.Builder>> captor = ArgumentCaptor.forClass(Consumer.class);
        verify(client).putItem(captor.capture());
        PutItemRequest.Builder builder = PutItemRequest.builder();
        captor.getValue().accept(builder);
        return builder.build();
    }
}
