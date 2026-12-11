# Consistent hashing backend

Spring Boot 3.5 / Java 21 API for the [parent consistent-hashing demo](../README.md). It solves the demo's core problem: route profile reads and writes across four PostgreSQL shards while topology changes are in progress.

```mermaid
flowchart LR
    UI[Dashboard] --> API[Spring Boot API]
    API --> Ring[Stable hash-ring snapshot]
    Ring --> PG[(Four PostgreSQL shards)]
    API <--> Redis[(Redis topology + Pub/Sub)]
```

## Purpose and decision

The backend uses Redis for persisted topology and Pub/Sub plus local in-memory ring snapshots for routing. A client-side hash-ring router avoids introducing a distributed database, while dual writes and explicit prepare/backfill/cutover/cleanup phases make scale changes observable. The alternative—modifying shard placement live without a target ring—could lose writes or route reads inconsistently. This is a single-instance learning implementation, not a production migration controller; see the [parent limitations](../README.md#edge-cases-and-limitations).

```bash
./gradlew test
./gradlew bootRun
```

Four independent Hikari pools target local PostgreSQL ports 5431–5434. Profile operations hold a stable ring snapshot; topology transitions establish a lock barrier. Dual writes are separate per-shard SQL operations, not a distributed transaction, and target-write failures are returned to the caller.

## Feature responsibilities

```mermaid
flowchart LR
    Admin[admin] --> Migration[migration]
    User[user] --> Common[common hashing]
    User --> Topology[topology]
    Migration --> Topology
    Migration --> PG[(PostgreSQL shards)]
    Topology <--> Redis[(Redis)]
```

| Package | Responsibility | Main decision |
| --- | --- | --- |
| `admin` | Exposes cluster status and guarded migration endpoints through DTOs. | Keeps the dashboard independent of Redis and JDBC implementation details. |
| `common` | Provides the immutable consistent-hash ring and bounded in-memory routing audit log. | Uses 150 SHA-256 virtual nodes per shard; a persistent audit store and rendezvous hashing are unnecessary for this demo. |
| `migration` | Implements prepare, backfill, cutover, and cleanup. | Dual-writes during backfill and removes non-owner copies only after cutover; a direct ring swap could lose existing or in-flight rows. |
| `topology` | Coordinates the authoritative ring, Redis configuration, Pub/Sub, and local snapshots. | Versioned Redis state plus an atomic local snapshot makes transitions visible; a read/write lock protects in-flight local operations. |
| `user` | Validates, routes, reads, upserts, and seeds user profiles. | Receives a stable ring snapshot and exposes shard, hash, and latency so routing remains observable. |

The user API provides `POST /api/users`, `GET /api/users/{userId}`, and `POST /api/users/seed?count=1000`.
Migration progress is intentionally process-local, and the backend is designed as a single-instance learning demo.

## API debugging logs

Every `/api/` request is logged at `INFO` with its method, path, query string, response status, and duration. Each response
includes an `X-Request-Id` header, and the same request ID is attached to all log lines emitted while handling that call.
The backend never logs profile request or response bodies, so email addresses, usernames, and passwords are not copied
into logs.

At `DEBUG`, logs also show the selected shard, hash, topology version, mode, target shard during dual-write, and cluster
counts. Migration transitions log scale-out, scale-in, backfill, cutover, and cleanup activity.

```bash
./gradlew bootRun
curl -i http://localhost:8080/api/admin/cluster-status
```

Typical request output:

```text
INFO  ... request=9f... ApiRequestLoggingFilter - API request started: method=GET path=/api/admin/cluster-status query=null
DEBUG ... request=9f... AdminClusterService - Cluster status: version=1 mode=NORMAL primary=[...] target=[...] counts=[...]
INFO  ... request=9f... ApiRequestLoggingFilter - API request completed: method=GET path=/api/admin/cluster-status status=200 durationMs=12
```

Change `logging.level.com.example.sharding` in `application.yml` to `info` to suppress detailed routing and topology
messages while retaining one start/completion log pair for every API call.

API reference: http://localhost:8080/swagger-ui.html.
