# Consistent hashing backend

Spring Boot 3.5 / Java 21 service for hash-ring routing and live PostgreSQL shard migration.

```bash
./gradlew test
./gradlew bootRun
```

Default topology is stored in Redis (`shard:ring:config`) and distributed on `shard-ring-updates`. Four independent
Hikari pools are configured for local PostgreSQL shards on ports 5431, 5432, 5433 and 5434. Profile reads/writes hold
a stable ring snapshot; topology transitions form a lock barrier with in-flight profile operations.

The scale sequence is `prepare-add` or `prepare-remove`, `migrate`, `cutover`, then `cleanup`. Dual writes use separate
per-shard SQL operations and are not a distributed database transaction. A target-write failure is returned to the
caller instead of being reported as success. The backend is a single-instance learning demo, not a production-safe
migration system; see the [module README](../README.md#edge-cases-and-limitations) for important failure scenarios.

API reference: http://localhost:8080/swagger-ui.html.
