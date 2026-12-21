# Fintech Bloom Filter

A Bloom-filter-based fraud and compliance screening feature for merchant IDs and card numbers. Redisson stores a shared
Bloom filter and an exact Redis map of active and removed values for authorization and UI observability.

## Decision: problem / alternatives / chosen approach

- **Problem:** Screening must be fast and never authorize a known blocked identifier.
- **Alternatives:** Query a relational block list for every payment, or authorize every Bloom positive directly.
- **Chosen approach:** Check Bloom membership and the authoritative Redis map for every identifier. Removal records a
  tombstone and rebuilds the filter from active entries because clearing shared Bloom bits would cause false negatives.

```mermaid
flowchart TD
    Request[Merchant + card number] --> Normalize
    Normalize --> Bloom[Check Redis Bloom filter]
    Bloom --> Exact{Redis exact map contains?}
    Exact -->|Yes| Blocked[BLOCKED: confirmed ban]
    Exact -->|No| Clear[AUTHORIZED]
```

## Layout

| Path | Purpose |
|---|---|
| `controller/` | `/api/fintech` REST endpoints |
| `service/` | Bloom-filter screening, seeding, blocking, and rebuild-based removal |
| `dto/` | Validation and response records |

## API

Configure startup blocks in `app.fintech.seeded-items` in `application.yml`. Use normalized lowercase values prefixed
with `merchant:` or `card:`. The configured list is inserted on startup and exposed by the status endpoint.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/fintech/screen` | Screen `merchantId` and a Luhn-valid `cardNumber` |
| `POST` | `/api/fintech/block` | Append a merchant ID or card number to the filter |
| `DELETE` | `/api/fintech/block` | Remove an active merchant ID or card number and rebuild the filter |
| `GET` | `/api/fintech/status` | Return seeded/added items and approximate element count |

## Run and verify

From `data-filter-bloom-cuckoo/backend/`:

```bash
docker compose -f ../docker-compose.yml up -d --wait
./gradlew bootRun
curl -s -H 'Content-Type: application/json' \
  -d '{"merchantId":"merchant-fraud-001","cardNumber":"4111111111111111"}' \
  http://localhost:8100/api/fintech/screen | jq
```

Expected outcome: HTTP 200 with `authorized: false` and a reason identifying the blocked merchant/card. A request with two
new values returns `authorized: true`.

```bash
curl -s -H 'Content-Type: application/json' \
  -d '{"merchantId":"merchant-new-123","cardNumber":""}' \
  http://localhost:8100/api/fintech/block | jq
curl -s http://localhost:8100/api/fintech/status | jq
```

Expected outcome: the block returns `added: true`; status lists `merchant-new-123` and increases the approximate count.

```bash
curl -s -X DELETE -H 'Content-Type: application/json' \
  -d '{"merchantId":"merchant-new-123"}' \
  http://localhost:8100/api/fintech/block | jq
```

Expected outcome: the response returns `removed: true`, status no longer lists the identifier, and screening authorizes
it. Seed removals remain removed after restart.

## Tests

```bash
./gradlew test --tests '*Fintech*'
REDIS_INTEGRATION_TESTS=true ./gradlew test --rerun-tasks
```

## Design notes and known gaps

- Bloom filters do not natively support safe deletion. Removal persists tombstones and rebuilds all active entries under
  a distributed lock, which makes removal O(n).
- Bloom filters have no false negatives when constructed correctly, but may produce false positives.
- The shared Redis map and filter persist in the Compose volume; the filter is repopulated from the map on startup.
- The single local Redis instance is not highly available. Redis errors fail screening rather than authorize requests.
- Use the same filter parameters for instances sharing a key prefix; a mismatch fails startup.
- The UI exposes exact inserted values only for educational inspection; those values should be access-controlled in a real
  sanctions system.
