package com.example.outbox.outbox;

/**
 * Builds GSI partition keys. READY events are spread over N shards so a busy aggregate type
 * does not pile up in one hot GSI partition; the shard is derived from the eventId, so it is stable.
 */
public final class OutboxKeys {

    private OutboxKeys() {
    }

    public static int shardOf(String eventId, int shardCount) {
        return Math.floorMod(eventId.hashCode(), shardCount);
    }

    public static String aggregationTypeStatus(String aggregateType, OutboxEventStatus status, int shard) {
        return aggregateType + "#" + status + "#" + shard;
    }

    public static String aggregationTypeStatus(String aggregateType, OutboxEventStatus status, String eventId,
            int shardCount) {
        return aggregationTypeStatus(aggregateType, status, shardOf(eventId, shardCount));
    }
}
