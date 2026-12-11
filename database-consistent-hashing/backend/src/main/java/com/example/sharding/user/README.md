# User profile feature

The user feature validates profile input, resolves the current ring snapshot, and routes JDBC operations to the owning
PostgreSQL shard. `UserProfileRepository` writes to the primary ring and conditionally writes to the target ring during
dual-write mode.

```mermaid
flowchart LR
  Controller --> Service --> Repository --> Ring[Primary / target rings]
  Ring --> PG1[(PostgreSQL shard)]
  Repository --> Audit[Routing audit log]
```

`POST /api/users` upserts a profile, `GET /api/users/{userId}` reads it, and `POST /api/users/seed?count=1000` creates
deterministic demo profiles. Responses include shard id, exact hash as a string, and operation latency.
