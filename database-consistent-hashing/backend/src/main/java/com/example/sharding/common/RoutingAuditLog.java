package com.example.sharding.common;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import org.springframework.stereotype.Component;

/** Thread-safe bounded in-memory audit log of recent routing decisions. */
@Component
public class RoutingAuditLog {

    private static final int MAX_ENTRIES = 50;
    private final ArrayDeque<RoutingAuditEntry> entries = new ArrayDeque<>();
    private final Clock clock;

    /**
     * Creates the audit log.
     *
     * @param clock application clock
     */
    public RoutingAuditLog(final Clock clock) {
        this.clock = clock;
    }

    /**
     * Records a routing event, retaining only the most recent 50 entries.
     *
     * @param action    operation name
     * @param userId    profile key, if any
     * @param shardId   shard involved
     * @param hashValue key hash, if any
     * @param detail    concise description
     */
    public synchronized void record(final String action, final String userId, final String shardId,
                                    final String hashValue, final String detail) {
        entries.addFirst(new RoutingAuditEntry(Instant.now(clock), action, userId, shardId, hashValue, detail));
        while (entries.size() > MAX_ENTRIES) {
            entries.removeLast();
        }
    }

    /**
     * Returns the recent routing events newest first.
     *
     * @return immutable snapshot of the log
     */
    public synchronized List<RoutingAuditEntry> recent() {
        return List.copyOf(entries);
    }
}
