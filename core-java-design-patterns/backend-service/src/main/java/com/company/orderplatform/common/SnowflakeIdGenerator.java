package com.company.orderplatform.common;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/**
 * Singleton Spring bean that produces process-unique sortable identifiers.
 */
@Component
public final class SnowflakeIdGenerator {

    private final long epoch = Instant.parse("2025-01-01T00:00:00Z").toEpochMilli();
    private final AtomicLong sequence = new AtomicLong();

    /**
     * Generates an identifier with a domain prefix.
     *
     * @param prefix identifier prefix
     * @return prefixed sortable identifier
     */
    public String generate(final String prefix) {
        final long timestamp = System.currentTimeMillis() - epoch;
        final long identifier = (timestamp << 12) | (sequence.getAndIncrement() & 0xFFF);
        return prefix + "-" + Long.toUnsignedString(identifier);
    }
}
