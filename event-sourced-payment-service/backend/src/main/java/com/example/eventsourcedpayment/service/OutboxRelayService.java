package com.example.eventsourcedpayment.service;

import com.example.eventsourcedpayment.model.OutboxStatus;
import com.example.eventsourcedpayment.repository.OutboxEventRow;
import com.example.eventsourcedpayment.repository.OutboxRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Claims due outbox rows, publishes them, and records retry state.
 */
@Service
@Transactional(readOnly = true)
@Slf4j
public class OutboxRelayService {

    private final OutboxRepository outboxRepository;
    private final EventDispatcher eventDispatcher;
    private final Clock clock;
    private final int batchSize;
    private final int maxAttempts;
    private final Duration initialBackoff;
    private final boolean enabled;

    /**
     * Creates the relay service.
     *
     * @param outboxRepository outbox persistence
     * @param eventDispatcher downstream publisher
     * @param clock relay clock
     * @param batchSize relay batch size
     * @param maxAttempts maximum failed delivery attempts
     * @param initialBackoff first retry delay
     * @param enabled scheduled polling switch
     */
    public OutboxRelayService(
            OutboxRepository outboxRepository,
            EventDispatcher eventDispatcher,
            Clock clock,
            @Value("${app.outbox.batch-size:20}") int batchSize,
            @Value("${app.outbox.max-attempts:5}") int maxAttempts,
            @Value("${app.outbox.initial-backoff:1s}") Duration initialBackoff,
            @Value("${app.outbox.enabled:true}") boolean enabled) {
        this.outboxRepository = outboxRepository;
        this.eventDispatcher = eventDispatcher;
        this.clock = clock;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
        this.initialBackoff = initialBackoff;
        this.enabled = enabled;
    }

    /**
     * Runs the scheduled relay loop.
     */
    @Scheduled(fixedDelayString = "${app.outbox.poll-interval:1s}")
    @Transactional
    public void scheduledRelay() {
        if (enabled) {
            relayNow();
        }
    }

    /**
     * Publishes one due batch immediately.
     *
     * @return number of rows processed
     */
    @Transactional
    public int relayNow() {
        final Instant now = clock.instant();
        final List<OutboxEventRow> rows = outboxRepository.claimDue(batchSize, now);
        for (OutboxEventRow row : rows) {
            publish(row, now);
        }
        return rows.size();
    }

    private void publish(OutboxEventRow row, Instant now) {
        try {
            eventDispatcher.publish(row.eventId(), row.eventType(), row.payload());
            outboxRepository.markPublished(row.outboxId(), now);
        } catch (RuntimeException exception) {
            final int retryCount = row.retryCount() + 1;
            final OutboxStatus status = retryCount >= maxAttempts
                    ? OutboxStatus.FAILED
                    : OutboxStatus.PENDING;
            final Duration delay = initialBackoff.multipliedBy(1L << Math.min(retryCount - 1, 10));
            final Instant nextAttemptAt = now.plus(delay);
            outboxRepository.markFailure(
                    row.outboxId(),
                    retryCount,
                    nextAttemptAt,
                    status,
                    exception.getMessage());
            log.warn("Outbox event {} delivery failed (attempt {}), status {}",
                    row.eventId(), retryCount, status);
        }
    }
}
