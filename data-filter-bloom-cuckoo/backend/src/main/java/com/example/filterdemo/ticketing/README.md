# Ticketing Cuckoo Filter

A temporary seat-hold feature for venue seats `A1`–`A10` and `B1`–`B10`. Redisson `RCuckooFilter` stores hold
membership in Redis, while an exact Redis map stores authoritative status, timestamps, and sold-seat state.

## Decision: problem / alternatives / chosen approach

- **Problem:** Held seats must reject double booking, then become available after checkout expires or is abandoned.
- **Alternatives:** A Bloom filter cannot safely delete values; a scan of a database on every action adds latency.
- **Chosen approach:** Use a Cuckoo filter for approximate hold membership and exact Redis reservation state for
  deterministic transitions. A distributed lock and conditional map updates coordinate instances. The filter is
  rebuilt on startup or after a marked interrupted update.

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE
    AVAILABLE --> HELD: POST hold/{seatId}
    HELD --> SOLD: POST confirm/{seatId}
    HELD --> AVAILABLE: DELETE release/{seatId}
    HELD --> AVAILABLE: 30-second expiration sweep
    SOLD --> SOLD
```

## Layout

| Path | Purpose |
|---|---|
| `controller/` | `/api/tickets` REST endpoints |
| `service/` | Atomic hold, release, confirm, expiry, and inventory logic |
| `scheduler/` | Scheduled expiration entry point |
| `dto/` | Seat state and response records |

## API

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/tickets/seats` | Return all 20 seats, statuses, and countdowns |
| `POST` | `/api/tickets/hold/{seatId}` | Create a 30-second Cuckoo-filter hold |
| `DELETE` | `/api/tickets/release/{seatId}` | Delete a hold immediately |
| `POST` | `/api/tickets/confirm/{seatId}` | Mark held seat `SOLD` and delete temporary membership |

## Run and verify

From `data-filter-bloom-cuckoo/backend/`:

```bash
docker compose -f ../docker-compose.yml up -d --wait
./gradlew bootRun
curl -s http://localhost:8100/api/tickets/seats | jq
curl -s -X POST http://localhost:8100/api/tickets/hold/A1 | jq
curl -i -X POST http://localhost:8100/api/tickets/hold/A1
curl -s -X DELETE http://localhost:8100/api/tickets/release/A1 | jq
curl -s -X POST http://localhost:8100/api/tickets/hold/A2 | jq
curl -s -X POST http://localhost:8100/api/tickets/confirm/A2 | jq
```

Expected outcomes: the first hold is `HELD`, a repeated hold is HTTP 409, release returns `AVAILABLE`, and confirmation
returns `SOLD` with `countdownSeconds: 0`. The scheduler runs every five seconds and deletes holds after 30 seconds.

## Tests

```bash
./gradlew test --tests '*Ticketing*'
REDIS_INTEGRATION_TESTS=true ./gradlew test --rerun-tasks --tests '*Ticketing*'
```

## Design notes and known gaps

- The 30-second hold accelerates a real 10-minute checkout for an interactive lab.
- Scheduler expiry can be observed 30–35 seconds after a hold unless another API request triggers immediate cleanup.
- The Compose Redis volume persists seat state. Use Redis 8.2 or another deployment supporting the `CF.*` commands.
- Redis updates to the filter and map are separate operations. The exact map determines availability; recovery rebuilds
  the filter, and complete Redis data loss requires an external authoritative backup.
- Holds have no ownership tokens, and instances should have synchronized clocks. This demo is not a production booking system.
- Invalid IDs, duplicate holds, missing holds, and illegal sold-seat transitions use structured RFC 7807 errors.
