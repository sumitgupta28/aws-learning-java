package com.example.outbox.outbox;

import java.time.Clock;
import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.outbox.config.AppProperties;
import com.example.outbox.order.Order;
import com.example.outbox.payment.PaymentEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.awspring.cloud.sqs.operations.SqsTemplate;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.UpdateItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

/**
 * Polling publisher: every poll interval, for each shard, read READY events whose nextAttemptAt has passed,
 * publish them to SQS and record the outcome. Every status write is conditional on the row still being READY,
 * so two relay instances cannot both record a result for the same event. Delivery is at-least-once: if the
 * SQS send succeeds but the status update fails, the event is sent again next run, so consumers must dedupe.
 */
@Component
@Slf4j
public class OutboxRelay {

    private final DynamoDbTable<OutboxEvent> outboxTable;
    private final SqsTemplate sqsTemplate;
    private final ObjectMapper objectMapper;
    private final AppProperties.Outbox config;
    private final String paymentQueue;
    private final Clock clock;

    public OutboxRelay(DynamoDbTable<OutboxEvent> outboxEventTable, SqsTemplate sqsTemplate, ObjectMapper objectMapper,
            AppProperties props, Clock clock) {
        this.outboxTable = outboxEventTable;
        this.sqsTemplate = sqsTemplate;
        this.objectMapper = objectMapper;
        this.config = props.outbox();
        this.paymentQueue = props.sqs().paymentQueue();
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval}")
    public void processOutbox() {
        long now = Instant.now(clock).getEpochSecond();
        int processed = 0;
        for (int shard = 0; shard < config.shardCount(); shard++) {
            processed += processShard(shard, now);
        }
        if (processed > 0) {
            log.info("Outbox relay run finished: {} event(s) processed", processed);
        }
    }

    private int processShard(int shard, long now) {
        String partition = OutboxKeys.aggregationTypeStatus(OutboxEvent.ORDER_AGGREGATE_TYPE, OutboxEventStatus.READY,
                shard);
        QueryEnhancedRequest query = QueryEnhancedRequest.builder()
                .queryConditional(QueryConditional.sortLessThanOrEqualTo(
                        Key.builder().partitionValue(partition).sortValue(now).build()))
                .limit(config.pageSize())
                .build();
        int count = 0;
        // Iterating the pages follows LastEvaluatedKey, so every due event of the shard is visited.
        for (var page : outboxTable.index(OutboxEvent.STATUS_INDEX).query(query)) {
            for (OutboxEvent event : page.items()) {
                processEvent(event);
                count++;
            }
        }
        return count;
    }

    void processEvent(OutboxEvent event) {
        try {
            if (Boolean.TRUE.equals(event.getSimulateFailure())) {
                throw new IllegalStateException("Simulated SQS failure (demo toggle)");
            }
            Order order = objectMapper.readValue(event.getPayload(), Order.class);
            sqsTemplate.send(paymentQueue, new PaymentEvent(event.getEventId(), order.getOrderId(), order.getPrice()));
            markSent(event);
            log.info("Outbox event SENT: eventId={} orderId={}", event.getEventId(), event.getAggregateId());
        } catch (RuntimeException | JsonProcessingException e) {
            markFailed(event, e);
        } finally {
            doConditionalUpdate(event);
        }
    }

    private void markSent(OutboxEvent event) {
        long now = Instant.now(clock).getEpochSecond();
        event.setStatus(OutboxEventStatus.SENT);
        event.setAggregationTypeStatus(OutboxKeys.aggregationTypeStatus(event.getAggregateType(),
                OutboxEventStatus.SENT, event.getEventId(), config.shardCount()));
        event.setTtl(now + config.sentTtl().toSeconds());
        event.setLastError(null);
    }

    private void markFailed(OutboxEvent event, Exception e) {
        long now = Instant.now(clock).getEpochSecond();
        event.setAttempts(event.getAttempts() + 1);
        event.setNextAttemptAt(now + config.retryDelay().toSeconds());
        event.setLastError(e.getMessage());
        if (event.getAttempts() >= config.maxAttempts()) {
            event.setStatus(OutboxEventStatus.DEAD);
            // All DEAD events share shard 0: they are rare and never polled.
            event.setAggregationTypeStatus(OutboxKeys.aggregationTypeStatus(event.getAggregateType(),
                    OutboxEventStatus.DEAD, 0));
            log.error("Outbox event DEAD after {} attempts: eventId={} error={}", event.getAttempts(),
                    event.getEventId(), e.getMessage());
        } else {
            log.warn("Outbox event send failed (attempt {}/{}), retry at {}: eventId={} error={}", event.getAttempts(),
                    config.maxAttempts(), Instant.ofEpochSecond(event.getNextAttemptAt()), event.getEventId(),
                    e.getMessage());
        }
    }

    private void doConditionalUpdate(OutboxEvent event) {
        Expression onlyIfReady = Expression.builder()
                .expression("#s = :ready")
                .putExpressionName("#s", "status")
                .putExpressionValue(":ready", AttributeValue.fromS(OutboxEventStatus.READY.name()))
                .build();
        try {
            outboxTable.updateItem(UpdateItemEnhancedRequest.builder(OutboxEvent.class)
                    .item(event)
                    .conditionExpression(onlyIfReady)
                    .build());
        } catch (ConditionalCheckFailedException e) {
            // Another relay instance already recorded a result for this event.
            log.debug("Outbox event {} no longer READY, skipping update", event.getEventId());
        }
    }
}
