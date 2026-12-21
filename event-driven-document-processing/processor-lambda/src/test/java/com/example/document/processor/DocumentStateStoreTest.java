package com.example.document.processor;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

import java.time.Instant;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DocumentStateStoreTest {

    @Test
    @SuppressWarnings("unchecked")
    void claimUsesConditionalPendingTransition() {
        final DynamoDbClient client = mock(DynamoDbClient.class);
        final DocumentStateStore store = new DocumentStateStore(client, "documents");

        assertThat(store.claim("document-1", Instant.parse("2026-12-20T12:00:00Z"))).isTrue();

        final ArgumentCaptor<Consumer<UpdateItemRequest.Builder>> request =
                ArgumentCaptor.forClass(Consumer.class);
        verify(client).updateItem(request.capture());
        final var builder = UpdateItemRequest.builder();
        request.getValue().accept(builder);
        assertThat(builder.build().conditionExpression()).contains("#status = :pending");
    }

    @Test
    @SuppressWarnings("unchecked")
    void duplicateClaimReturnsFalse() {
        final DynamoDbClient client = mock(DynamoDbClient.class);
        doThrow(ConditionalCheckFailedException.builder().build())
                .when(client).updateItem(any(Consumer.class));
        final DocumentStateStore store = new DocumentStateStore(client, "documents");

        assertThat(store.claim("document-1", Instant.parse("2026-12-20T12:00:00Z"))).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void completeStoresOutputsAndThumbnail() {
        final DynamoDbClient client = mock(DynamoDbClient.class);
        final DocumentStateStore store = new DocumentStateStore(client, "documents");

        store.complete("document-1", new ProcessingResult(
                "processed/document-1/image.png",
                "thumbnails/document-1/thumbnail.png",
                Map.of("width", "640")), Instant.parse("2026-12-20T12:00:00Z"));

        final ArgumentCaptor<Consumer<UpdateItemRequest.Builder>> request =
                ArgumentCaptor.forClass(Consumer.class);
        verify(client).updateItem(request.capture());
        final var builder = UpdateItemRequest.builder();
        request.getValue().accept(builder);
        assertThat(builder.build().updateExpression()).contains("thumbnailKey = :thumbnailKey");
    }
}
