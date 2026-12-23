package com.payments.cqrs.outbox;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * Exposes transactional outbox health through Micrometer.
 */
@Component
public class OutboxMetrics {

    private final OutboxRelayRepository repository;
    private final Clock clock;

    /**
     * Registers outbox gauges.
     *
     * @param repository relay-side outbox repository
     * @param clock metric observation clock
     * @param meterRegistry Micrometer registry
     */
    public OutboxMetrics(
            OutboxRelayRepository repository,
            Clock clock,
            MeterRegistry meterRegistry) {
        this.repository = repository;
        this.clock = clock;
        Gauge.builder("outbox.pending.count", this, OutboxMetrics::pendingCount)
                .description("Number of pending payment outbox rows")
                .strongReference(true)
                .register(meterRegistry);
        Gauge.builder("outbox.dead_letter.count", this, OutboxMetrics::deadLetterCount)
                .description("Number of dead-letter payment outbox rows")
                .strongReference(true)
                .register(meterRegistry);
        Gauge.builder("outbox.lag.seconds", this, OutboxMetrics::pendingLagSeconds)
                .description("Age of the oldest pending payment outbox row")
                .baseUnit("seconds")
                .strongReference(true)
                .register(meterRegistry);
    }

    private double pendingCount() {
        return repository.countByStatus(OutboxStatus.PENDING);
    }

    private double deadLetterCount() {
        return repository.countByStatus(OutboxStatus.DEAD_LETTER);
    }

    private double pendingLagSeconds() {
        return repository.pendingLagSeconds(clock.instant());
    }
}
