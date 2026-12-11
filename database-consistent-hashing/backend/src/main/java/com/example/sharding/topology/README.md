# Topology feature

`ShardTopologyManager` stores the versioned topology JSON in Redis at `shard:ring:config`. Local updates atomically
replace a `RingState` containing newly built primary and target rings, then publish to `shard-ring-updates`. Profile
operations hold a read lock on one snapshot; topology changes take the write lock, forming a barrier before enabling
dual-write or changing the primary ring. Other application instances reload the persisted topology when they receive
the Pub/Sub message.

```mermaid
flowchart LR
  Admin[Migration service] -->|write JSON| Redis[(Redis)]
  Admin -->|publish update| Channel[shard-ring-updates]
  Channel --> Listener[Topology listener]
  Listener --> Snapshot[AtomicReference RingState]
```
