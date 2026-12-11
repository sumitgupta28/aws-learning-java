# PostgreSQL Consistent Hashing Demo

A **local learning demo**, not a production-ready migration system. It illustrates routing user profiles across four
PostgreSQL databases, coordinating ring configuration through Redis, and visualizing a dual-write migration in React.
Read [Edge cases and limitations](#edge-cases-and-limitations) before running migrations with live writes or data
you cannot afford to lose.

## Decision: problem / alternatives / chosen approach

- **Problem:** Adding or removing database shards must limit data movement while writes continue.
- **Alternatives:** Re-shard by simple modulo hashing, or pause writes for a full rebuild.
- **Chosen approach:** Use a Redis-coordinated consistent-hash ring and staged dual-write, backfill, verification,
  and cutover APIs so the migration workflow can be demonstrated visibly.

## Architecture

```mermaid
flowchart LR
  UI[React dashboard] --> API[Spring Boot API]
  API --> H[Primary and target hash rings]
  H --> DB1[(pg-shard-1)]
  H --> DB2[(pg-shard-2)]
  H --> DB3[(pg-shard-3)]
  H --> DB4[(pg-shard-4)]
  API <--> R[(Redis config and Pub/Sub)]
```

The original request is preserved in the four Markdown files at this directory's root. The [updated prompts](prompt/)
describe the implemented design and its limitations; they do not imply those limitations have been fixed.

## Start the local infrastructure

Start from this directory. The PostgreSQL host ports are **5431, 5432, 5433 and 5434** for shards 1–4, respectively;
all use container port 5432. Redis uses host port 6379. Ensure these ports and the fixed container names are available.

```bash
docker compose up -d
docker exec -it pg-shard-1 psql -U postgres -d user_profiles -c "SELECT COUNT(*) FROM users;"
docker exec -it pg-shard-2 psql -U postgres -d user_profiles -c "SELECT COUNT(*) FROM users;"
docker exec -it pg-shard-3 psql -U postgres -d user_profiles -c "SELECT COUNT(*) FROM users;"
docker exec -it pg-shard-4 psql -U postgres -d user_profiles -c "SELECT COUNT(*) FROM users;"
```

`docker-compose up -d` is an alternative on systems with the standalone Compose command. Named volumes preserve
PostgreSQL and Redis data across container recreation; `init.sql` runs only when a PostgreSQL data directory is first
initialized. Changing the SQL script does not migrate an existing volume.

If upgrading from the previous host-port **5435** mapping, run `docker compose up -d pg-shard-4` from this directory to
recreate only that container with port 5434, then restart the backend to load its new configuration. The named database
volume is retained; do not remove volumes if you need the data. A container recreation briefly interrupts that shard.

### Inspect Redis without RedisInsight

RedisInsight is not required. Read the persisted ring configuration with `redis-cli` inside the Redis container:

```bash
docker exec -it redis-coordinator redis-cli
GET shard:ring:config
```

For a one-line command:

```bash
docker exec redis-coordinator redis-cli --raw GET shard:ring:config
```

If `jq` is installed, format the JSON response:

```bash
docker exec redis-coordinator redis-cli --raw GET shard:ring:config | jq
```

If `redis-cli` is installed on the host, query the published port directly:

```bash
redis-cli -h localhost -p 6379 --raw GET shard:ring:config | jq
```

To watch topology updates published during prepare and cutover operations:

```bash
docker exec -it redis-coordinator redis-cli
SUBSCRIBE shard-ring-updates
```

## Run the application

Requires Java 21 and Node.js. The backend listens on port 8080 and the frontend dev server on port 5173.
From the repository root, use separate terminals:

```bash
cd database-consistent-hashing/backend && ./gradlew bootRun
```

```bash
cd database-consistent-hashing/frontend && npm install && npm run dev
```

Open http://localhost:5173. API documentation is at http://localhost:8080/swagger-ui.html.
Run `./gradlew test` from `backend/` and `npm run lint && npm run build` from `frontend/`.

## API and migration workflow

| Endpoint | Behavior |
| --- | --- |
| `POST /api/users` | Create or update `{ "userId", "username", "email" }`. |
| `GET /api/users/{userId}` | Read from the current primary-ring owner; returns 404 if absent. |
| `POST /api/users/seed?count=1000` | Upsert `user_1` through `user_N`; count must be 1–100,000. |
| `GET /api/admin/cluster-status` | Topology, per-shard counts and up to five IDs, backfill progress and recent routing events. |

## Migration steps

Use the four steps **in order for every migration**: prepare, backfill, cutover, cleanup. Do not start a subsequent
migration until cleanup completes. This ordering is important because the backend does not fully enforce it; see the
[edge cases and limitations](#edge-cases-and-limitations). Seed requests are upserts: repeating them overwrites
matching demo profiles.

### Migration APIs

| Endpoint | Behavior | Migration step |
| --- | --- | --- |
| `POST /api/admin/shards/prepare-add?newShardId=pg-shard-4` | Enter dual-write mode and add a target shard. | Prepare |
| `POST /api/admin/shards/prepare-remove?removeShardId=pg-shard-3` | Enter dual-write mode and remove a target shard. | Prepare |
| `POST /api/admin/shards/migrate` | Run backfill synchronously; another request can poll cluster status while it runs. | Backfill |
| `POST /api/admin/shards/cutover` | Promote the target ring when the local progress reports `COMPLETED`. | Cutover |
| `POST /api/admin/shards/cleanup` | Delete copies not owned by the current primary ring while in `NORMAL` mode. | Cleanup |

```mermaid
flowchart LR
  P[1. Prepare] --> B[2. Backfill]
  B --> V{Progress COMPLETED?}
  V -- No --> B
  V -- Yes --> C[3. Cutover]
  C --> K[4. Cleanup]
  K --> N[Next migration]
```

### 1. Prepare

Choose exactly one operation: add a configured target shard or remove a current primary shard. Preparing switches the
cluster to `DUAL_WRITE`, creates the target ring, and keeps the primary ring active for reads.

```bash
# Add pg-shard-4
curl -X POST 'http://localhost:8080/api/admin/shards/prepare-add?newShardId=pg-shard-4'

# Or remove pg-shard-3
curl -X POST 'http://localhost:8080/api/admin/shards/prepare-remove?removeShardId=pg-shard-3'
```

Before continuing, check `cluster-status` and verify the expected target ring, primary shards, and `DUAL_WRITE` state.

### 2. Backfill

Copy rows from the current primary shards to the target owner while dual writes continue for new profile changes.
Backfill is synchronous for the calling request; use another terminal to poll status while it runs.

```bash
curl -X POST 'http://localhost:8080/api/admin/shards/migrate'
curl 'http://localhost:8080/api/admin/cluster-status'
```

Do not cut over until the latest backfill reports `COMPLETED`. If it reports `FAILED`, inspect the failure message,
correct the local problem, and rerun backfill. Polling or a completed HTTP response alone is not a cross-process data
safety check; use one backend instance for this demo.

### 3. Cutover

Promote the target ring only after the completed backfill for the currently prepared migration. Reads and normal writes
then use the new primary ring.

```bash
curl -X POST 'http://localhost:8080/api/admin/shards/cutover'
curl 'http://localhost:8080/api/admin/cluster-status'
```

Verify that the cluster is back in `NORMAL` mode, the expected primary shards are active, and reads for representative
profiles succeed before starting cleanup.

### 4. Cleanup

Remove physical copies that are not owned by the newly promoted primary ring. Cleanup runs only after cutover has
returned the cluster to `NORMAL` mode.

```bash
curl -X POST 'http://localhost:8080/api/admin/shards/cleanup'
curl 'http://localhost:8080/api/admin/cluster-status'
```

Wait for cleanup to finish and confirm the per-shard counts and samples before beginning another migration. Cleanup
deletes demo copies; it does not reconcile divergent values.

## Decisions and changes beyond the original prompts

### Infrastructure and packaging

- The project has separate `backend/` (Gradle Groovy, Java 21, Spring Boot 3.5.6) and `frontend/` (Vite, React,
  TypeScript, Tailwind, Axios and Lucide) directories. Bean Validation, Lombok, Springdoc/OpenAPI, JUnit and Mockito
  were added for validation, documentation and tests.
- PostgreSQL data and Redis append-only data use named Docker volumes. PostgreSQL containers have readiness checks.
  The local demo uses `postgres` / `password` and `user_profiles`; these credentials are not production-safe.
- Shard 4 temporarily used host port 5435 because 5434 was occupied; it has been restored to **5434** after that
  conflict was removed. The other shard ports remain 5431–5433.

### Routing and topology

- SHA-256's first eight bytes become a **signed** Java `long`; a `TreeMap` uses signed ordering, with 150 virtual
  nodes per shard. The first clockwise owner is chosen, wrapping to the first entry when necessary. Constructed rings
  are sealed before publication. The 64-bit hash is returned as a **decimal string**, avoiding JavaScript number
  precision loss; latency is elapsed milliseconds.
- The default Redis configuration is version 1, `NORMAL`, with shards 1–3 in both lists. Each local topology update,
  including prepare and cutover, increments the version, writes JSON to `shard:ring:config`, swaps the local ring
  snapshot, then publishes `shard-ring-updates`. Listeners reload Redis and apply a newer version.
- Each backend process has a fair read/write lock: profile reads and writes use a stable local ring snapshot and
  local topology changes wait for those operations to finish. This lock does **not** coordinate other processes.
- Four Hikari pools connect to `localhost` with the local demo credentials. The frontend defaults to
  `http://localhost:8080` and may override it with `VITE_API_URL`; the backend allows CORS for
  `http://localhost:5173`.

### Profiles, migration and administration

- Profile input uses validation: nonblank values, email format, and maximum lengths matching the table. `POST` is an
  upsert and returns 200 with the saved profile, primary shard, exact hash string and elapsed time. Only create/update,
  read and seed are implemented; there are no separate delete, list or update endpoints.
- Normal writes go to the primary owner; during `DUAL_WRITE`, a second upsert is performed only if the target owner is
  different. Errors are surfaced to the caller, but the first write is not rolled back if the second fails.
- Backfill first loads rows from all primary shards into memory, recording each source shard, then inserts rows whose
  target differs using `ON CONFLICT DO NOTHING`. This avoids counting rows copied into a later-scanned shard during
  that same backfill. `rowsTotal` is the number collected; `rowsScanned`, `rowsMoved`, status, timestamps and failure
  message are exposed in process memory. Rows moved counts successful inserts, not conflicts. Backfilled rows receive
  a new `updated_at` rather than retaining their source timestamp. The backfill endpoint blocks until completion; the
  dashboard uses a 30-second HTTP timeout.
- The service checks common invalid transitions and allows one backfill at a time per process. However, the completed
  state is **not bound to a migration version**, so the cutover check alone is not a reliable safety gate.
- Cluster cards compute percentages from **physical** rows across all four databases; duplicate copies during
  migration count more than once. Samples are sorted IDs, limited to five per shard. A primary shard remains labelled
  `PRIMARY` during dual-write; only a target-only shard is labelled `TARGET / DUAL-WRITE`.
- Routing events are a bounded, newest-first, **per-process in-memory** log of 50 entries. The simulator alternates
  new writes and reads of previously created traffic users at up to five requests per second, with at most one
  in-flight request; slower requests lower the rate.

## Edge cases and limitations

### Handled in the demo

- Empty rings cannot route; topology validation rejects empty lists, duplicate IDs and unknown configured shards.
- Invalid profile payloads and out-of-range seed counts are rejected. Missing profiles return 404. Illegal arguments
  and migration state errors return 400; Spring data-access failures are surfaced as 503 problem responses.
- Adding an already-primary or unknown shard, removing a non-primary shard or the last primary shard, preparing while
  already in dual-write mode, and running backfill outside dual-write mode are rejected.
- A second simultaneous backfill in the same process is rejected. Backfill failures update the in-memory status to
  `FAILED`; backfill inserts are repeatable in the sense that existing target rows are not overwritten.
- In one backend process, the topology lock protects an in-flight routed profile operation from a **local** ring swap.
  Backfill collects source rows before inserting, so its inserts do not inflate that run's scan total.
- An empty cluster reports zero percent shares. The dashboard displays backend errors, polls without overlapping
  status requests, and uses hash strings to display all 64 bits accurately.

### Not covered or not guaranteed

- **Atomic dual writes and recovery:** PostgreSQL shard writes are independent. If the primary succeeds and the target
  fails, the client receives an error but the primary stays changed. There is no durable retry queue, distributed
  transaction, reconciliation, or automatic protection against a later cutover losing that change. Even a retry
  can race with other writes. The simulator's counts are not proof of zero downtime or data consistency.
- **Concurrent updates to the same user:** independent primary/target upserts can interleave differently across
  requests. The two shards may end with different values even when both requests succeed. No per-key versioning or
  ordering resolves conflicts.
- **Stale copies and repeated migrations:** `ON CONFLICT DO NOTHING` never refreshes an existing target row. Stale
  orphan copies, including those left after an incomplete cleanup or a failed write, can win over newer primary
  data. The scan does not filter source rows to only those currently owned by that source. Cleanup before another
  migration is essential, but is not enforced and does not repair divergent target values.
- **Migration-version safety:** preparing a new migration resets local progress to `IDLE`, but progress is still not
  associated with a durable topology version. Cleanup is permitted in any `NORMAL` state, including before a cutover.
  Always execute each step explicitly and verify the current migration; do not rely on these guards as a data-safety
  guarantee.
- **Process restart and UI recovery:** topology persists in Redis, but migration progress, lock state, audit events and
  dashboard wizard selection do not. A restart during dual-write loses progress; rerun backfill through the API
  before cutover. A browser refresh or reset can lose the wizard's active step, so the dashboard alone cannot always
  resume an in-progress migration.
- **Multiple backend instances:** Pub/Sub is asynchronous and ephemeral, and the locks and progress are local. There
  is no distributed barrier, compare-and-set, leader election, missed-message replay or reconciliation after
  disconnect. Concurrent topology changes can overwrite one another and instances can route with different versions.
  Use one backend instance for this demo.
- **Scale and availability:** all source rows are collected in memory and scanned shard by shard, not as a
  transactionally consistent cross-shard snapshot. Large datasets can exhaust memory or exceed the UI's 30-second
  timeout; an HTTP timeout does not guarantee the server stopped. There is no cancellation or resumable checkpoint.
  Cluster status requires all four databases, including standby shards; a failed shard can fail the entire status
  request. The dashboard can retain the last successful cluster snapshot while reporting an error, so it may be stale.
  There is no replica failover.
- **Hash collisions:** a collision between virtual-node hashes overwrites the earlier node in the `TreeMap`; there is
  no separate collision resolution. SHA-256 truncation makes this unlikely, not impossible.
- **Security and operations:** the application has no authentication or authorization for profile or destructive
  admin APIs. Credentials, ports and CORS are for local use only. There is no TLS, backups, audit persistence,
  automatic schema migration of existing volumes, or production deployment configuration.
- **Interface scope:** the dashboard has a dark audit console but no dark/light theme toggle. The migration controls
  list only currently standby shards as add candidates and current primary shards as remove candidates; API callers
  remain responsible for validating the intended migration sequence.
