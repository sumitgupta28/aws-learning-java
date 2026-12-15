# Fintech Bloom Filter

A Bloom-filter-based fraud and compliance screening feature for merchant IDs and card hashes. Redisson stores a shared,
append-only Bloom filter and an exact Redis map of seeded/added values for authorization and UI observability.

## Decision: problem / alternatives / chosen approach

- **Problem:** Screening must be fast and never authorize a known blocked identifier.
- **Alternatives:** Query a relational block list for every payment, or authorize every Bloom positive directly.
- **Chosen approach:** Check Bloom membership and the authoritative Redis map for every identifier. This prevents
  incomplete filter state and false positives from changing authorization decisions, but does not reduce Redis lookups.

```mermaid
flowchart TD
    Request[Merchant + card hash] --> Normalize
    Normalize --> Bloom[Check Redis Bloom filter]
    Bloom --> Exact{Redis exact map contains?}
    Exact -->|Yes| Blocked[BLOCKED: confirmed ban]
    Exact -->|No| Clear[AUTHORIZED]
```

## Layout

| Path | Purpose |
|---|---|
| `controller/` | `/api/fintech` REST endpoints |
| `service/` | Bloom-filter screening, seeding, and insert-only updates |
| `dto/` | Validation and response records |

## API

Configure startup blocks in `app.fintech.seeded-items` in `application.yml`. Use normalized lowercase values prefixed
with `merchant:` or `card:`. The configured list is inserted on startup and exposed by the status endpoint.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/fintech/screen` | Screen `merchantId` and `cardHash` |
| `POST` | `/api/fintech/block` | Append a merchant ID or card hash to the filter |
| `GET` | `/api/fintech/status` | Return seeded/added items and approximate element count |

## Run and verify

From `data-filter-bloom-cuckoo/backend/`:

```bash
docker compose -f ../docker-compose.yml up -d --wait
./gradlew bootRun
curl -s -H 'Content-Type: application/json' \
  -d '{"merchantId":"merchant-fraud-001","cardHash":"card-safe"}' \
  http://localhost:8100/api/fintech/screen | jq
```

Expected outcome: HTTP 200 with `authorized: false` and a reason identifying the blocked merchant/card. A request with two
new values returns `authorized: true`.

```bash
curl -s -H 'Content-Type: application/json' \
  -d '{"merchantId":"merchant-new-123","cardHash":""}' \
  http://localhost:8100/api/fintech/block | jq
curl -s http://localhost:8100/api/fintech/status | jq
```

Expected outcome: the block returns `added: true`; status lists `merchant-new-123` and increases the approximate count.

## Tests

```bash
./gradlew test --tests '*Fintech*'
REDIS_INTEGRATION_TESTS=true ./gradlew test --rerun-tasks
```

## Design notes and known gaps

- Bloom filters do not support deletion, so the block list intentionally has no delete endpoint.
- Bloom filters have no false negatives when constructed correctly, but may produce false positives.
- The shared Redis map and filter persist in the Compose volume; the filter is repopulated from the map on startup.
- The single local Redis instance is not highly available. Redis errors fail screening rather than authorize requests.
- Use the same filter parameters for instances sharing a key prefix; a mismatch fails startup.
- The UI exposes exact inserted values only for educational inspection; those values should be access-controlled in a real
  sanctions system.
