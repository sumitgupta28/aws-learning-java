package com.example.outboxcdc.payment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class PaymentListenerTest {

    DynamoDbEnhancedClient client = mock(DynamoDbEnhancedClient.class);
    PaymentListener listener;
    PaymentEvent event = new PaymentEvent("evt-1", "o-1", new BigDecimal("10.00"));

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        listener = new PaymentListener(client, mock(DynamoDbTable.class), mock(DynamoDbTable.class),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void duplicateEventIsAcknowledged() {
        failWith("ConditionalCheckFailed", "None");
        assertThatCode(() -> listener.onPayment(event)).doesNotThrowAnyException();
    }

    @Test
    void orderNotPendingIsAcknowledged() {
        failWith("None", "ConditionalCheckFailed");
        assertThatCode(() -> listener.onPayment(event)).doesNotThrowAnyException();
    }

    @Test
    void otherCancellationIsRethrownForRedelivery() {
        failWith("TransactionConflict", "None");
        assertThatThrownBy(() -> listener.onPayment(event)).isInstanceOf(TransactionCanceledException.class);
    }

    @SuppressWarnings("unchecked")
    private void failWith(String first, String second) {
        TransactionCanceledException ex = TransactionCanceledException.builder()
                .cancellationReasons(CancellationReason.builder().code(first).build(),
                        CancellationReason.builder().code(second).build())
                .build();
        when(client.transactWriteItems(any(Consumer.class))).thenThrow(ex);
    }
}
