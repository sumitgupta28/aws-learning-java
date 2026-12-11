# Admin feature

`AdminClusterController` exposes the live topology, per-shard row counts and samples, backfill progress, and the newest
50 routing events through `GET /api/admin/cluster-status`. The migration routes are exposed under
`/api/admin/shards/*`.

```mermaid
flowchart LR
  Dashboard --> Controller --> ClusterService
  ClusterService --> PG[(Four PostgreSQL shards)]
  ClusterService --> Topology[Atomic ring snapshot]
  ClusterService --> Audit[Routing events]
```
