package com.example.outbox.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.example.outbox.config.AppProperties;
import com.example.outbox.order.Order;
import com.example.outbox.order.OrderStatus;
import com.example.outbox.payment.PaymentEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import io.awspring.cloud.sqs.operations.SqsTemplate;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.model.UpdateItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

class OutboxRelayTest {

    static final Instant NOW = Instant.parse("2026-11-23T10:00:00Z");
    static final String QUEUE = "payments";

    @SuppressWarnings("unchecked")
    DynamoDbTable<OutboxEvent> table = mock(DynamoDbTable.class);
    SqsTemplate sqs = mock(SqsTemplate.class);
    ObjectMapper mapper = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    OutboxRelay relay;

    @BeforeEach
    void setUp() {
        var props = new AppProperties(new AppProperties.Tables("o", "e", "p"), new AppProperties.Sqs(QUEUE),
                new AppProperties.Outbox(Duration.ofSeconds(5), 3, Duration.ofSeconds(60), 4, Duration.ofDays(1), 100));
        relay = new OutboxRelay(table, sqs, mapper, props, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void successfulSendMarksEventSentWithTtl() throws Exception {
        OutboxEvent event = readyEvent(false, 0);

        relay.processEvent(event);

        verify(sqs).send(eq(QUEUE), eq(new PaymentEvent(event.getEventId(), "order-1", new BigDecimal("12.50"))));
        OutboxEvent saved = savedEvent();
        assertThat(saved.getStatus()).isEqualTo(OutboxEventStatus.SENT);
        assertThat(saved.getAggregationTypeStatus()).startsWith("Order#SENT#");
        assertThat(saved.getTtl()).isEqualTo(NOW.getEpochSecond() + Duration.ofDays(1).toSeconds());
    }

    @Test
    void failedSendSchedulesRetry() throws Exception {
        OutboxEvent event = readyEvent(true, 0);

        relay.processEvent(event);

        verify(sqs, never()).send(any(String.class), any(PaymentEvent.class));
        OutboxEvent saved = savedEvent();
        assertThat(saved.getStatus()).isEqualTo(OutboxEventStatus.READY);
        assertThat(saved.getAttempts()).isEqualTo(1);
        assertThat(saved.getNextAttemptAt()).isEqualTo(NOW.getEpochSecond() + 60);
        assertThat(saved.getLastError()).contains("Simulated");
        assertThat(saved.getTtl()).isNull();
    }

    @Test
    void thirdFailureMarksEventDead() throws Exception {
        OutboxEvent event = readyEvent(true, 2);

        relay.processEvent(event);

        OutboxEvent saved = savedEvent();
        assertThat(saved.getStatus()).isEqualTo(OutboxEventStatus.DEAD);
        assertThat(saved.getAttempts()).isEqualTo(3);
        assertThat(saved.getAggregationTypeStatus()).isEqualTo("Order#DEAD#0");
    }

    @Test
    void updateIsConditionalOnReadyAndRaceIsIgnored() throws Exception {
        when(table.updateItem(any(UpdateItemEnhancedRequest.class)))
                .thenThrow(ConditionalCheckFailedException.builder().message("not ready").build());

        assertThatNoException().isThrownBy(() -> relay.processEvent(readyEvent(false, 0)));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<UpdateItemEnhancedRequest<OutboxEvent>> req = ArgumentCaptor.forClass(UpdateItemEnhancedRequest.class);
        verify(table).updateItem(req.capture());
        assertThat(req.getValue().conditionExpression().expression()).isEqualTo("#s = :ready");
    }

    private OutboxEvent savedEvent() {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<UpdateItemEnhancedRequest<OutboxEvent>> req = ArgumentCaptor.forClass(UpdateItemEnhancedRequest.class);
        verify(table).updateItem(req.capture());
        return req.getValue().item();
    }

    private OutboxEvent readyEvent(boolean simulateFailure, int attempts) throws Exception {
        Order order = Order.builder().orderId("order-1").bookIsbn("isbn").price(new BigDecimal("12.50"))
                .status(OrderStatus.PENDING).createdAt(NOW).build();
        String eventId = "evt-1";
        return OutboxEvent.builder()
                .eventId(eventId)
                .status(OutboxEventStatus.READY)
                .aggregateType("Order")
                .aggregateId("order-1")
                .eventType("OrderCreated")
                .createdAt(NOW)
                .nextAttemptAt(NOW.getEpochSecond())
                .aggregationTypeStatus(OutboxKeys.aggregationTypeStatus("Order", OutboxEventStatus.READY, eventId, 4))
                .attempts(attempts)
                .payload(mapper.writeValueAsString(order))
                .simulateFailure(simulateFailure ? Boolean.TRUE : null)
                .build();
    }
}
