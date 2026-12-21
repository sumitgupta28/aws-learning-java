# Distributed Bloom & Cuckoo Filter Lab

A full-stack reference application comparing a rebuildable **Bloom filter** fraud screen with a deletable **Cuckoo
filter** seat-hold workflow. The Java 21/Spring Boot backend exposes two independent feature APIs, while a React 19 +
Tailwind workbench makes false-positive behavior, rebuild-based sanctions removal, expiration, double-book rejection, release, and
confirmation visible.

---

* **Bloom filters** and **Cuckoo filters** are space-efficient probabilistic data structures for set membership 
testing: both guarantee **zero false negatives** ("definitely not in set") while allowing a bounded **false-positive rate** ("probably in set").

* The key difference comes down to **deletions**, **space efficiency at low error rates**, and **load behavior**: 
Cuckoo filters support native item removal and often beat Bloom filters on space when the target false-positive rate is under ~3%, whereas Bloom filters excel on large append-only streams with smooth degradation as capacity fills.

---

### How They Work

* **Bloom Filter:** Uses a bit array of size $m$ (initialized to `0`) and $k$ independent hash functions. Inserting an element sets the $k$ corresponding bit positions to `1`. A lookup checks whether all $k$ bits are `1`—if any bit is `0`, the element is definitely absent.
* **Cuckoo Filter:** Uses a compact hash table of buckets that store short item **fingerprints** (bit-strings derived from the key). Each element has two candidate buckets linked via XOR symmetry; if both are full, an existing fingerprint can be evicted ("kicked") to its alternate bucket up to a bounded relocation chain.

---

### Key Trade-Offs

| Dimension | Bloom Filter | Cuckoo Filter |
| --- | --- | --- |
| **Deletions** | **Not natively safe** (this demo persists exact membership and rebuilds the bit array from active values) | **Yes** (delete a matching fingerprint from either candidate bucket, provided no duplicate collisions are risked) |
| **Space Efficiency** | Very strong for large append-only sets or higher false-positive tolerances | Often **smaller** than Bloom filters when target false-positive rate is **< ~3%** |
| **Lookup Speed & Cache Locality** | Checks $k$ bit locations (can incur more scattered memory accesses as $k$ grows) | Checks **2 buckets** (typically strong cache locality in practice) |
| **Insertion & Saturation Behavior** | Degrades smoothly as bits fill (false-positive rate rises gradually; no hard insertion failure) | Can fail or slow down near high table load (~90–95%+) if relocation chains hit their limit, requiring resize/rebuild |
| **Duplicate Keys** | Transparent | Requires care if inserting identical keys multiple times (deleting once can remove a fingerprint still needed by a duplicate) |

---

### When to Choose Which

* **Choose a Bloom Filter** when your workload is mostly **append-only** (such as LSM-tree/SSTable key checks, log/event deduplication, or crawler URL sets), you want simple sizing math with predictable degradation, and items do not need to be deleted. See the [Cuckoo filter vs. Bloom filter comparison](https://medium.com/techlog/cuckoo-filter-vs-bloom-filter-from-a-gophers-perspective-94d5e6c53299) and [Redis Cuckoo filter documentation](https://redis.io/docs/latest/develop/data-types/probabilistic/cuckoo-filter/) for practical examples.
* **Choose a Cuckoo Filter** when elements **expire or get removed frequently** (such as active session/token tracking, short-lived reservations, or dynamic cache admission/eviction) and you want native deletions without rebuilding the structure or paying counting-Bloom overhead. More formal details are available in the [Cuckoo filter overview on Wikipedia](https://en.wikipedia.org/wiki/Cuckoo_filter) and the [Cuckoo filter paper](https://www.cs.cmu.edu/~dga/papers/cuckoo-conext2014.pdf).

If you share your **expected item count**, **target false-positive rate**, and **delete/update rate**, we can size parameters or map out concrete architectures for your use case.

## Decision: problem / alternatives / chosen approach

- **Problem:** Fraud screening and temporary seat holds need extremely fast membership checks, but their deletion and
  correctness requirements differ.
- **Alternatives:** Store every check in a relational table, retain everything in a Java set, or use one filter for both
  workflows. Those approaches either add storage/latency or make deletion semantics misleading.
- **Chosen approach:** Redisson's Redis-backed `RBloomFilter` provides rebuildable membership for sanctions, and
  `RCuckooFilter` provides deletable approximate membership for short-lived seats. Both use authoritative Redis maps.

```mermaid
flowchart LR
    UI[React workbench :5173] -->|POST /api/fintech| FIN[Fintech controller]
    FIN --> FS[Fraud service]
    FS --> BF[Redis Bloom filter]
    FS --> BLOCKED[Redis exact block list]

    UI -->|REST /api/tickets| TICK[Ticketing controller]
    TICK --> TS[Seat service]
    TS --> CF[Redis Cuckoo filter]
    TS --> STATE[Redis hold timestamps + sold seats]
    SCHED[5-second expiration scheduler] --> TS
```

## Layout

| Path | Contents |
|---|---|
| `backend/` | Standalone Spring Boot 3.5+ Gradle Groovy backend on port 8100 |
| `backend/src/main/java/com/example/filterdemo/fintech/` | Bloom-filter fraud and sanctions feature |
| `backend/src/main/java/com/example/filterdemo/ticketing/` | Cuckoo-filter seat hold feature and expiration scheduler |
| `backend/src/main/java/com/example/filterdemo/exception/` | Shared RFC 7807 exception handling |
| `frontend/` | React 19, Vite, Tailwind CSS, React Router UI on port 5173 |
| `CHANGELOG.md` | Project changes |

## Ports

| Component | Host port |
|---|---:|
| Spring Boot backend | **8100** |
| React/Vite frontend | **5173** |
| Redis (Docker Compose) | **6388** |

Fintech and ticketing state are shared through Redis and survive backend restarts.

## Prerequisites

JDK 21+, Node 20+, npm, Docker with Compose, and the included Gradle wrapper.

## Run locally

All commands start from `data-filter-bloom-cuckoo/`.

The Compose service uses Redis 8.2, which includes the `CF.*` commands required by `RCuckooFilter`. If upgrading an
existing Redis 7.4 container, back up its volume first and recreate it with the command below. The named volume is
preserved; avoid downgrading after Redis 8 has written Cuckoo-filter data.

### 1. Start the backend

```bash
docker compose up -d --wait
cd backend
./gradlew bootRun
```

Verify health at <http://localhost:8100/actuator/health> and Swagger UI at
<http://localhost:8100/swagger-ui/index.html>.

### 2. Start the frontend

```bash
cd frontend
npm install
npm run dev
```

Open <http://localhost:5173>. Vite proxies `/api` to `http://localhost:8100`; override the target by running the backend on
that port or set `VITE_API_BASE_URL` for a deployed backend.

## End-to-end verification

### Bloom filter fraud screen

```bash
curl -s http://localhost:8100/api/fintech/status | jq
curl -s http://localhost:8100/api/fintech/redis | jq   # raw Redis keys behind the filter

curl -s -H 'Content-Type: application/json' \
  -d '{"merchantId":"merchant-fraud-001","cardNumber":"4111111111111111"}' \
  http://localhost:8100/api/fintech/screen | jq
# authorized: false; reason identifies the blocked merchant

curl -s -H 'Content-Type: application/json' \
  -d '{"merchantId":"merchant-new-demo","cardNumber":""}' \
  http://localhost:8100/api/fintech/block | jq
# added: true and the seededItems/addedItems status lists are available from /status

curl -s -X DELETE -H 'Content-Type: application/json' \
  -d '{"merchantId":"merchant-new-demo"}' \
  http://localhost:8100/api/fintech/block | jq
# removed: true and the Bloom bit array is rebuilt from the remaining active entries
```

Bloom membership cannot be deleted by clearing shared bits safely. The delete endpoint records a tombstone in the
authoritative Redis hash, then rebuilds the Bloom filter from active entries under the distributed initialization
lock. Tombstones keep configured seed values removed across application restarts; adding the same identifier again
reactivates it.

### Cuckoo filter seat holds

```bash
curl -s http://localhost:8100/api/tickets/seats | jq
curl -s http://localhost:8100/api/tickets/redis | jq   # raw Redis keys behind the filter
curl -i -X POST http://localhost:8100/api/tickets/hold/A1
curl -i -X POST http://localhost:8100/api/tickets/hold/A1
# the repeated hold returns HTTP 409/double-booking conflict
curl -i -X DELETE http://localhost:8100/api/tickets/release/A1
curl -i -X POST http://localhost:8100/api/tickets/hold/A2
curl -i -X POST http://localhost:8100/api/tickets/confirm/A2
# A2 returns status SOLD and countdownSeconds 0
```

Held seats expire after 30 seconds for the lab demonstration. A scheduler checks every 5 seconds and deletes expired
holds from the filter and Redis state. Confirmed seats remain `SOLD` in Redis.

## Tests and builds

```bash
cd backend
./gradlew test bootJar
REDIS_INTEGRATION_TESTS=true ./gradlew test --rerun-tasks

cd ../frontend
npm test
npm run build
```

Backend tests cover screening, blocking and rebuilding after removal, seat hold conflicts, release, confirmation, expiration state, and
validation/error contracts. The opt-in Redis integration tests require the Compose service and use isolated keys.
The frontend build is the strict type-check/build gate.

## Configuration

| Variable | Component | Purpose |
|---|---|---|
| `SERVER_PORT` | backend | HTTP port; default `8100` |
| `CORS_ALLOWED_ORIGINS` | backend | Allowed browser origins; default `http://localhost:5173` |
| `FINTECH_REDIS_ADDRESS` | backend | Shared Redis URL for both features; default `redis://localhost:6388` |
| `FINTECH_REDIS_PORT` | Compose | Published Redis port; default `6388`; update the address too if changed |
| `FINTECH_REDIS_KEY_PREFIX` | backend | Redis key namespace; default `filter-demo:fintech` |
| `TICKETING_REDIS_KEY_PREFIX` | backend | Redis key namespace; default `filter-demo:ticketing` |
| `VITE_API_BASE_URL` | frontend build/runtime config | Optional API base URL; empty uses Vite proxy |

`app.fintech.seeded-items`, `expected-insertions`, and `false-positive-probability` are set in backend `application.yml`.
Instances sharing a namespace must use the same Bloom parameters. Changing parameters requires a new namespace or an
explicitly managed rebuild; startup rejects mismatches. Seed entries are added on startup, not removed when configuration
changes. Compose uses a named Redis volume, append-only persistence and `appendfsync always`; `docker compose down`
preserves the volume.

## Design notes and known gaps

- Bloom membership is checked alongside the authoritative Redis map on every screening decision. This avoids incorrect
  authorization if the filter is incomplete and resolves false positives, but does not reduce Redis lookups.
- The Bloom filter is repopulated from the map on startup. Redis failures fail the request rather than authorizing it.
  A missing authoritative map is rejected when detectable. Complete Redis data loss cannot be detected from Redis alone;
  the single Compose instance is not a highly available or production-grade authoritative store.
- Bloom removals rebuild the bit array. This is correct for the demo but adds O(n) work and briefly serializes writes
  under the distributed lock; very large production filters should use a versioned key swap or another deletable
  structure instead.
- Ticketing uses a distributed lock and conditional Redis map updates; exact seat state, not the Cuckoo filter, decides
  availability. The filter is rebuilt from the map on startup and after an interrupted marked update. Redis operations
  are not a single transaction; filter state may temporarily diverge. Instances should use synchronized clocks.
- Seat expiration is accelerated from the described real-world 10-minute checkout to 30 seconds for an interactive demo.
- All resources are unauthenticated and holds are not tied to an owner; these are learning-lab defaults, not
  production security or durability choices.
