# CQRS Payments Service

CQRS payment service demonstrating strict command/query package separation, optimistic concurrency, a
transactional outbox, idempotent PostgreSQL projections, and keyset pagination.

## Decision: problem / alternatives / chosen approach

- **Problem:** Payment state and downstream delivery must remain consistent without sharing mutable tables with
  query traffic.
- **Alternatives:** Synchronous event publication, poll-only change tracking, or a broker-backed source of truth.
- **Chosen approach:** Store current state in `write_model.payments`, enqueue the corresponding JSONB event in
  `write_model.outbox_events` in the same transaction, then relay it into `read_model.payment_summary_view` with a
  version-guarded upsert.
- **Trade-off:** Query responses are eventually consistent and command endpoints return `202 Accepted`.

## Architecture

```mermaid
flowchart LR
    Client -->|"commands :8080"| Command["Command side"]
    Command --> Payments[("write_model.payments")]
    Command --> Outbox[("write_model.outbox_events")]
    Relay["Outbox relay"] --> Outbox
    Relay --> Projector["PaymentEventProjector"]
    Projector --> Summary[("read_model.payment_summary_view")]
    Client -->|"queries :8080"| Query["Query side"]
    Query --> Summary
```

## Project layout

| Path | Purpose |
|---|---|
| `cqrs-payments-service-backend/` | Self-contained Gradle Spring Boot backend |
| `frontend/` | React, TypeScript, Vite, and Tailwind command/query console on port `5181` |
| `cqrs-payments-service-backend/src/main/java/com/payments/cqrs/` | Root Spring Boot application package |
| `command/` | Command controllers, services, DTOs, domain, repositories, and exceptions |
| `outbox/` | Concurrent-safe relay, retry state, dead letters, and Micrometer gauges |
| `query/` | Read-only API, keyset pagination, cursor signing, and idempotent projector |
| `common/config/` | Shared clock and infrastructure configuration |
| `common/exceptions/` | RFC 7807 global exception handling |
| `cqrs-payments-service-backend/src/main/resources/db/migration/` | Flyway write/read schema migrations |
| `cqrs-payments-service-backend/src/main/resources/application.yml` | Runtime configuration |
| `docker-compose.yml` | PostgreSQL 16 on host port `5434` |

## Prerequisites

- Java 21
- Docker with Docker Compose
- Ports `8080` and `5434` available

## Local startup

Run infrastructure commands from `cqrs-payments-service/`.

```bash
docker compose up -d
```

Run backend commands from `cqrs-payments-service/cqrs-payments-service-backend/`.

```bash
./gradlew bootRun
```

Start the frontend in a second terminal from `cqrs-payments-service/frontend/`.

```bash
npm install
npm run dev
```

Open <http://localhost:5181>. The `/transactions` route posts payment commands and the `/payments` route queries
the projected read model. Vite proxies `/api` to the backend at `http://localhost:8080`.

The first application startup runs both Flyway migrations against database `cqrs_payments`.

## Command APIs

| Operation | Endpoint |
|---|---|
| Idempotent authorize/create | `POST /api/v1/commands/payments/authorize` |
| Capture | `POST /api/v1/commands/payments/{id}/capture` |
| Refund | `POST /api/v1/commands/payments/{id}/refund` |
| Cancel | `POST /api/v1/commands/payments/{id}/cancel` |

All successful commands return `202 Accepted` and a `Location` header pointing to the future query endpoint. Payment
state and the corresponding `PENDING` outbox event commit in one transaction.

## Query APIs

| Operation | Endpoint |
|---|---|
| Get projected payment | `GET /api/v1/queries/payments/{id}` |
| List merchant payments | `GET /api/v1/queries/payments?merchantId=...&limit=20&cursor=...` |

Queries read only `read_model.payment_summary_view`. Merchant lists use merchant-bound HMAC cursors and keyset
pagination on `(created_at, payment_id)`.

## Outbox and observability

The relay claims due rows with `FOR UPDATE SKIP LOCKED`. Projection and publication acknowledgment execute in a
nested savepoint; malformed or failed events can be rolled back to the savepoint while the outer transaction records
the retry. Retries use exponential backoff and move to `DEAD_LETTER` at the configured maximum.

Prometheus exposes:

- `outbox_pending_count`
- `outbox_dead_letter_count`
- `outbox_lag_seconds`

## Verify completed phases

```bash
cd cqrs-payments-service-backend
./gradlew clean test bootJar
curl http://localhost:8080/actuator/health
cd ..
docker compose exec postgres psql -U cqrs -d cqrs_payments \
  -c "\dn" \
  -c "\dt write_model.*" \
  -c "\dt read_model.*"
```

Expected:

- Gradle tests and `app.jar` build successfully.
- Health returns `{"status":"UP"}`.
- `write_model.payments`, `write_model.outbox_events`, and `read_model.payment_summary_view` exist.
- Flyway reports both V1 and V2 migrations as successful.
- Domain invariant and command-service unit tests pass.
- Relay, cursor, duplicate/out-of-order projection, and live dead-letter flows pass.
- Testcontainers suites verify idempotency, transaction rollback, relay processing, projection guards, and paging.
- ArchUnit verifies command/query package boundaries and controller layering.

Frontend verification:

```bash
cd frontend
npm run build
npm test
```

If port `8080` is already used by another repository demo, stop that service or temporarily run this service with
`cd cqrs-payments-service-backend && SERVER_PORT=18080 ./gradlew bootRun`. The committed/default port remains
`8080`.

## Data reset

```bash
docker compose down -v
```

`-v` deletes the local PostgreSQL volume and causes Flyway to recreate the schemas on the next startup.

## Configuration

| Setting | Default | Override |
|---|---|---|
| `server.port` | `8080` | `SERVER_PORT` |
| PostgreSQL URL | `jdbc:postgresql://localhost:5434/cqrs_payments` | `SPRING_DATASOURCE_URL` |
| PostgreSQL username | `cqrs` | `SPRING_DATASOURCE_USERNAME` |
| PostgreSQL password | `cqrs` | `SPRING_DATASOURCE_PASSWORD` |
| Outbox polling | `1s` | `OUTBOX_POLL_INTERVAL` |
| Outbox batch size | `20` | `OUTBOX_BATCH_SIZE` |
| Outbox retries | `5` | `OUTBOX_MAX_RETRIES` |
| Query cursor secret | Development default | `QUERY_CURSOR_SECRET` |

Detailed contracts are in [requirements.md](./requirements.md) and [api-details.md](./api-details.md).

## Phase status

| Phase | Status |
|---|---|
| Phase 1: scaffold and Flyway | Complete |
| Phase 2: command side and RFC 7807 handling | Complete |
| Phase 3: outbox relay, query projection, and metrics | Complete |
| Phase 4: integration and architecture tests | Complete |
