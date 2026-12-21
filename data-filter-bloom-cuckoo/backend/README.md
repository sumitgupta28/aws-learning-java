# Data Filters Backend

A Java 21 / Spring Boot 3.5 demonstration of Bloom and Cuckoo filters.
The fintech feature uses Redis/Redisson `RBloomFilter` plus an authoritative Redis map; ticketing uses `RCuckooFilter`
plus shared exact seat state so false positives do not affect booking decisions.

## Decision: problem / alternatives / chosen approach

**Problem:** demonstrate probabilistic membership filters without exposing their false-positive behavior as incorrect
business outcomes. 

**Alternatives:** use only exact hash sets, persist state, or use a filter without an authoritative
check.
 
**Chosen approach:** check the shared Bloom filter and exact Redis map for every fintech decision. The exact map
protects against incomplete filter state and false positives, at the cost of a Redis lookup on each check. Ticketing
coordinates transitions across instances using a Redis lock and conditional updates.

```mermaid
flowchart LR
    Client[Client on localhost:5173] -->|REST| F[Fintech API]
    Client -->|REST| T[Ticketing API]
    F --> B[Redis Bloom filter]
    F --> A[Redis exact blocked-identifier map]
    T --> C[Redis Cuckoo filter]
    T --> S[Redis exact seat state]
    Scheduler[5-second scheduler] -->|expire at 30 seconds| S
```

## Layout

| Path | Purpose |
| --- | --- |
| `com.example.filterdemo.fintech` | Identifier block list and screening |
| `com.example.filterdemo.ticketing` | Twenty-seat hold/confirm lifecycle |
| `com.example.filterdemo.exception` | RFC 7807 global exception handling |
| `com.example.filterdemo.config` | CORS and clock configuration |

| Component | Port |
| --- | --- |
| Spring Boot backend | 8100 |
| Permitted UI origin | `http://localhost:5173` |
| OpenAPI UI | `http://localhost:8100/swagger-ui/index.html` |

## Prerequisites and startup

Install JDK 21 and Docker Compose. From this directory:

```bash
docker compose -f ../docker-compose.yml up -d --wait
./gradlew test
./gradlew bootRun
```

The health endpoint is `http://localhost:8100/actuator/health`. Fintech and ticketing state persist in the Compose Redis
volume. Redis 8.2 or another Redis deployment supporting the `CF.*` commands is required.

## Verification

```bash
curl -s http://localhost:8100/api/fintech/screen \
  -H 'Content-Type: application/json' \
  -d '{"merchantId":"merchant-fraud-001","cardNumber":"4111111111111111"}'
# expected authorized: false and reason: BANNED_MERCHANT

curl -s -X POST http://localhost:8100/api/tickets/hold/A7
# expected HTTP 201 and status: HELD

curl -s -X POST http://localhost:8100/api/tickets/confirm/A7
# expected status: SOLD; this seat does not expire
```

Unconfirmed holds expire once their 30-second deadline is reached; expiration is swept every five seconds. `DELETE /api/tickets/release/{seatId}` releases an active hold. `GET /api/tickets/seats` always returns all twenty seats.

## Tests and development

```bash
./gradlew test
REDIS_INTEGRATION_TESTS=true ./gradlew test --rerun-tasks
./gradlew bootJar
java -jar build/libs/data-filter-bloom-cuckoo-backend-0.0.1-SNAPSHOT.jar
```

Tests cover service state transitions, deterministic expiration, seeded Bloom entries, validation, and MockMvc responses.
Redis integration tests require the Compose service. See the project README for Redis configuration and limitations.
