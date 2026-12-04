package com.example.notification.worker;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * DOWN only if the polling thread died (ECS then replaces the task). Queue/AWS errors are reported as details but
 * keep the worker UP: restarting would not fix a missing queue.
 */
@Component("sqsPoller")
public class PollerHealthIndicator implements HealthIndicator {

    private final SqsPollingWorker worker;

    public PollerHealthIndicator(SqsPollingWorker worker) {
        this.worker = worker;
    }

    @Override
    public Health health() {
        Health.Builder builder = worker.isPollerAlive() ? Health.up() : Health.down();
        if (worker.lastPollAt() != null) {
            builder.withDetail("lastPollAt", worker.lastPollAt().toString());
        }
        if (worker.lastError() != null) {
            builder.withDetail("lastError", worker.lastError());
        }
        return builder.build();
    }
}
