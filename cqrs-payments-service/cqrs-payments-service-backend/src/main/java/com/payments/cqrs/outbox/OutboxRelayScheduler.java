package com.payments.cqrs.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Relays due transactional outbox rows into the payment read model.
 */
@Service
@Transactional
public class OutboxRelayScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final OutboxRelayRepository outboxRepository;
    private final OutboxProjectionDispatcher dispatcher;
    private final Clock clock;
    private final boolean enabled;
    private final int batchSize;
    private final int maxRetries;
    private final Duration initialBackoff;
    private final Duration maximumBackoff;

    /**
     * Creates the outbox relay scheduler.
     *
     * @param outboxRepository relay-side outbox repository
     * @param dispatcher savepoint-isolated projection dispatcher
     * @param clock relay clock
     * @param enabled scheduled relay switch
     * @param batchSize maximum rows per batch
     * @param maxRetries maximum failed attempts
     * @param initialBackoff first retry delay
     * @param maximumBackoff retry delay ceiling
     */
    public OutboxRelayScheduler(
            OutboxRelayRepository outboxRepository,
            OutboxProjectionDispatcher dispatcher,
            Clock clock,
            @Value("${app.outbox.enabled:true}") boolean enabled,
            @Value("${app.outbox.batch-size:20}") int batchSize,
            @Value("${app.outbox.max-retries:5}") int maxRetries,
            @Value("${app.outbox.initial-backoff:1s}") Duration initialBackoff,
            @Value("${app.outbox.maximum-backoff:1m}") Duration maximumBackoff) {
        this.outboxRepository = outboxRepository;
        this.dispatcher = dispatcher;
        this.clock = clock;
        this.enabled = enabled;
        this.batchSize = batchSize;
        this.maxRetries = maxRetries;
        this.initialBackoff = initialBackoff;
        this.maximumBackoff = maximumBackoff;
    }

    /**
     * Runs the scheduled relay loop when enabled.
     */
    @Scheduled(fixedDelayString = "${app.outbox.poll-interval:1s}")
    public void scheduledRelay() {
        if (enabled) {
            relayBatch();
        }
    }

    /**
     * Claims and processes one due outbox batch.
     *
     * @return number of claimed rows
     */
    public int relayBatch() {
        final Instant now = clock.instant();
        final List<OutboxEventRow> rows = outboxRepository.claimDue(now, batchSize);
        for (OutboxEventRow row : rows) {
            relay(row, now);
        }
        return rows.size();
    }

    private void relay(OutboxEventRow row, Instant now) {
        try {
            final boolean advanced = dispatcher.dispatch(row, now);
            LOG.atInfo()
                    .addKeyValue("outboxId", row.id())
                    .addKeyValue("paymentId", row.aggregateId())
                    .addKeyValue("eventType", row.eventType())
                    .addKeyValue("aggregateVersion", row.aggregateVersion())
                    .addKeyValue("retryCount", row.retryCount())
                    .addKeyValue("projectionAdvanced", advanced)
                    .log("Published payment outbox event");
        } catch (RuntimeException exception) {
            scheduleRetry(row, now, exception);
        }
    }

    private void scheduleRetry(OutboxEventRow row, Instant now, RuntimeException exception) {
        final int retryCount = Math.addExact(row.retryCount(), 1);
        final OutboxStatus status = retryCount >= maxRetries
                ? OutboxStatus.DEAD_LETTER
                : OutboxStatus.PENDING;
        final Instant nextAttemptAt = status == OutboxStatus.DEAD_LETTER
                ? now
                : now.plus(backoff(retryCount));
        outboxRepository.markFailed(row.id(), retryCount, status, nextAttemptAt);
        LOG.atWarn()
                .setCause(exception)
                .addKeyValue("outboxId", row.id())
                .addKeyValue("paymentId", row.aggregateId())
                .addKeyValue("eventType", row.eventType())
                .addKeyValue("aggregateVersion", row.aggregateVersion())
                .addKeyValue("retryCount", retryCount)
                .addKeyValue("status", status)
                .log("Payment outbox delivery failed");
    }

    private Duration backoff(int retryCount) {
        final int shift = Math.min(Math.max(0, retryCount - 1), 30);
        long seconds;
        try {
            seconds = Math.multiplyExact(initialBackoff.toSeconds(), 1L << shift);
        } catch (ArithmeticException exception) {
            seconds = Long.MAX_VALUE;
        }
        final long cappedSeconds = Math.min(seconds, maximumBackoff.toSeconds());
        return Duration.ofSeconds(cappedSeconds);
    }
}
