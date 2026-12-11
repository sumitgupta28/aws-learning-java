# Shared hashing and routing components

`ConsistentHashRing` uses 150 SHA-256 virtual nodes per shard. Rings are constructed afresh for every topology update;
the populated ring rejects further mutation before the manager publishes it to readers. `RoutingAuditLog` retains the
latest 50 operations in memory.
