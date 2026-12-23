package com.example.eventsourcedpayment.service;

import com.example.eventsourcedpayment.exceptions.OutboxRelayException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * In-process downstream sink that can simulate failures and deduplicate event IDs.
 */
@Service
@Slf4j
public class SimulatedEventDispatcher implements EventDispatcher {

    private final AtomicBoolean failureEnabled = new AtomicBoolean();
    private final AtomicInteger failuresRemaining = new AtomicInteger();
    private final ConcurrentHashMap<UUID, String> deliveredEvents = new ConcurrentHashMap<>();

    /**
     * Publishes or deduplicates an event.
     *
     * @param eventId unique event identifier
     * @param eventType stable event type
     * @param payload serialized event payload
     */
    @Override
    public void publish(UUID eventId, String eventType, String payload) {
        if (failureEnabled.get() && (failuresRemaining.get() == -1 || failuresRemaining.getAndDecrement() > 0)) {
            throw new OutboxRelayException("Simulated downstream failure");
        }
        final String previous = deliveredEvents.putIfAbsent(eventId, eventType);
        if (previous != null) {
            log.info("Deduplicated downstream event {}", eventId);
            return;
        }
        log.info("Published {} event {} to simulated downstream", eventType, eventId);
    }

    /**
     * Enables or disables simulated downstream failures.
     *
     * @param enabled failure switch
     * @param failureCount number of failures, or {@code -1} until disabled
     */
    public void configureFailures(boolean enabled, int failureCount) {
        failuresRemaining.set(enabled ? failureCount : 0);
        failureEnabled.set(enabled);
    }

    /**
     * Reports whether failure simulation is active.
     *
     * @return simulation state
     */
    public boolean failureEnabled() {
        return failureEnabled.get()
                && (failuresRemaining.get() == -1 || failuresRemaining.get() > 0);
    }
}
