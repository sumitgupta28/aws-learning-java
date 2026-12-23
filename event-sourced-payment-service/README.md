# Event-Sourced Payment Service

An event-sourced payment demo with an atomic transactional outbox, asynchronous CQRS projections, retryable delivery,
aggregate time travel, and a React dashboard. PostgreSQL is the command-side source of truth; all read models are
replaceable projections.

## Decision: problem / alternatives / chosen approach

- **Problem:** A mutable payment row loses lifecycle history and creates a dual-write gap when publishing changes.
- **Alternatives:** CRUD plus audit columns, change-data capture without an explicit delivery queue, or an external
  event broker as the payment source of truth.
- **Chosen approach:** Append immutable events and outbox rows in one PostgreSQL transaction, publish at least once
  through an idempotent dispatcher, and rebuild CQRS views from ordered `global_position` values.
- **Trade-off:** The first implementation uses an in-process simulated sink. It demonstrates delivery semantics
  without requiring Kafka, SQS, or payment-gateway infrastructure.

## Architecture

```mermaid
flowchart LR
    UI["React visualizer :5173"] -->|"/api"| API["Spring Boot :8080"]
    API -->|commands and event reads| PG[("PostgreSQL 16 :5432")]
    API --> Relay["Scheduled outbox relay"]
    Relay --> Sink["Idempotent simulated downstream"]
    PG --> Projector["Ordered CQRS projector"]
    Projector --> Summary[("payment_summary_view")]
    Projector --> Timeline[("payment_audit_timeline")]
    Projector --> Ledger[("daily_settlement_ledger")]
```

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant API as Payment command service
    participant ES as event_store
    participant OB as outbox_events
    participant Relay
    participant Sink

    Client->>API: Command + expectedVersion
    API->>ES: Load and rehydrate events
    API->>API: Enforce lifecycle and amount invariants
    API->>ES: Append next-version event
    API->>OB: Insert same event in outbox
    API-->>Client: Resulting payment
    Relay->>OB: Claim due row with FOR UPDATE SKIP LOCKED
    Relay->>Sink: Publish using eventId
    Relay->>OB: Mark PUBLISHED or schedule retry
```

The event append and outbox insert use one Spring transaction. `uq_aggregate_version` enforces optimistic
concurrency. Event-store updates and deletes are rejected by a PostgreSQL trigger.

## Repository layout

| Path | Purpose | Port |
|---|---|---:|
| `backend/` | Spring Boot 3.5, Java 21, JdbcTemplate, Flyway | `8080` |
| `frontend/` | React 19, Vite, TypeScript, Tailwind CSS | `5173` |
| `docker-compose.yml` | PostgreSQL, backend, and frontend | `5432` |
| `requirement.md` | Full implementation and architecture contract | - |

Backend packages:

| Package | Responsibility |
|---|---|
| `controller/` | REST commands, queries, outbox, projection, and seed controls |
| `service/` | Aggregate commands, atomic persistence, relay, projections, and sample data |
| `repository/` | PostgreSQL event store, outbox, checkpoints, and read models |
| `model/` | `PaymentIntent`, sealed event records, and enums |
| `dto/` | Immutable request/response records |
| `exceptions/` | Domain, concurrency, persistence errors, and RFC 7807 handling |

## Prerequisites

- Java 21
- Node.js 20+ for local frontend development
- Docker and Docker Compose
- Ports `5432`, `8080`, and `5173` available

Do not run another repository module on these ports at the same time.

## Start the full stack

```bash
cd event-sourced-payment-service
docker compose up --build -d
docker compose ps
```

Expected URLs:

- Visualizer: <http://localhost:5173>
- Backend: <http://localhost:8080>
- Swagger UI: <http://localhost:8080/swagger-ui/index.html>
- Health: <http://localhost:8080/actuator/health>
- PostgreSQL: `localhost:5432` (database/user/password: `payments`)

Compose waits for PostgreSQL health before starting the backend, and for backend health before starting the frontend.

## Development without containers

Start PostgreSQL:

```bash
cd event-sourced-payment-service
docker compose up -d postgres
```

Start the backend:

```bash
cd event-sourced-payment-service/backend
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew bootRun
```

On non-macOS systems, set `JAVA_HOME` to a Java 21 installation or rely on the active Java 21 runtime.

Start the frontend in a second terminal:

```bash
cd event-sourced-payment-service/frontend
npm install
npm run dev
```

Vite proxies `/api` to `http://localhost:8080`.

## Verify the implementation

Run backend tests with PostgreSQL available:

```bash
cd event-sourced-payment-service
docker compose up -d postgres
cd backend
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew clean test bootJar
```

Run frontend tests and the type/build gate:

```bash
cd event-sourced-payment-service/frontend
npm test
npm run build
```

Phase gates:

| Phase | Verification |
|---|---|
| 1 | Flyway V1-V4 and aggregate invariant/rehydration tests pass |
| 2 | Atomic event/outbox inserts, idempotency, and stale-version HTTP `409` pass |
| 3 | Relay retry, projection replay/idempotency, time travel, rebuild, and ledger tests pass |
| 4 | Vitest passes and `npm run build` completes |
| 5 | Clean Compose stack becomes healthy and the smoke flow below succeeds |

## End-to-end smoke flow

```bash
cd event-sourced-payment-service

# Create representative INITIATED, AUTHORIZED, CAPTURED, PARTIALLY_REFUNDED,
# CANCELLED, and AUTHORIZATION_FAILED examples.
curl -sS -X POST http://localhost:8080/api/admin/seed

# Process outbox rows.
curl -sS -X POST http://localhost:8080/api/admin/outbox/relay-now

# Replay projections if the scheduled worker has not caught up yet.
curl -sS -X POST http://localhost:8080/api/admin/projections/rebuild

# Inspect read models and operational state.
curl -sS http://localhost:8080/api/payments
curl -sS http://localhost:8080/api/ledger/daily
curl -sS http://localhost:8080/api/admin/outbox
curl -sS http://localhost:8080/api/admin/projections/checkpoint
```

Expected results:

- Seed creates six payment aggregates on the first call and zero on subsequent calls.
- Payments include all documented lifecycle states.
- Outbox rows become `PUBLISHED`.
- The projector checkpoint equals the latest global event position.
- Timeline and settlement ledger totals do not double-count after repeated rebuilds.

## Failure and retry demonstration

```bash
curl -sS -X POST http://localhost:8080/api/admin/outbox/simulate-failure \
  -H 'Content-Type: application/json' \
  -d '{"enabled":true,"failureCount":2}'

curl -sS -X POST http://localhost:8080/api/admin/outbox/relay-now
curl -sS 'http://localhost:8080/api/admin/outbox?status=PENDING'
```

Retries use exponential backoff. `retry_count` counts failed delivery attempts; at five attempts the row becomes
`FAILED` by default. Disable simulation or wait for the scheduled relay to observe recovery:

```bash
curl -sS -X POST http://localhost:8080/api/admin/outbox/simulate-failure \
  -H 'Content-Type: application/json' \
  -d '{"enabled":false,"failureCount":0}'
```

## Configuration

| Variable | Default | Purpose |
|---|---:|---|
| `SERVER_PORT` | `8080` | Backend HTTP port |
| `SPRING_DATASOURCE_URL` | local payments JDBC URL | PostgreSQL connection |
| `SPRING_DATASOURCE_USERNAME` | `payments` | Local database user |
| `SPRING_DATASOURCE_PASSWORD` | `payments` | Local-only database password |
| `OUTBOX_RELAY_ENABLED` | `true` | Scheduled relay |
| `OUTBOX_BATCH_SIZE` | `20` | Due-row claim size |
| `OUTBOX_MAX_ATTEMPTS` | `5` | Failed attempts before `FAILED` |
| `OUTBOX_INITIAL_BACKOFF` | `1s` | First retry delay |
| `PROJECTION_ENABLED` | `true` | Scheduled projection polling |
| `PROJECTION_BATCH_SIZE` | `100` | Projection batch size |
| `VITE_API_URL` | empty | Frontend same-origin API base |
| `CORS_ALLOWED_ORIGINS` | not needed with proxy/Nginx | Optional if serving UI separately |

Local credentials are for learning only and must not be reused outside local development.

## Data reset and port collisions

Stop containers while preserving data:

```bash
cd event-sourced-payment-service
docker compose down
```

Remove immutable event history and all projections:

```bash
cd event-sourced-payment-service
docker compose down -v
```

Compose intentionally fails instead of choosing alternate ports. Stop services using `5432`, `8080`, or `5173`
before startup.

## Production deployment notes

```mermaid
flowchart TB
    Browser --> Edge["HTTPS load balancer"]
    Edge --> Static["Versioned frontend assets"]
    Edge --> API["Private Spring Boot replicas"]
    API --> PG[("Managed PostgreSQL Multi-AZ")]
    Relay["Relay workers"] --> PG
    Relay --> Broker["SQS / SNS / Kafka sink"]
    Projector["Coordinated projector workers"] --> PG
    API --> Secrets["Secrets manager"]
    API --> Observability["Logs, metrics, traces, alarms"]
```

Deployment stages:

1. Build immutable backend and frontend images.
2. Run Flyway as a controlled forward-only release step.
3. Deploy backend to private container tasks behind TLS.
4. Use managed PostgreSQL with backups, point-in-time recovery, and Multi-AZ.
5. Replace `SimulatedEventDispatcher` with an idempotent SQS, SNS+SQS, or Kafka publisher.
6. Add alerts for outbox age, terminal failures, projection lag, HTTP 5xx, and database saturation.
7. Coordinate checkpoint ownership before scaling projector replicas.
8. Roll out database-compatible application versions; do not modify committed migrations.

## Known gaps

- The downstream sink is in memory and is not durable like a production broker.
- There is no authentication, authorization, multi-tenancy, or PCI-compliant payment processing.
- Projection rebuild is synchronous and intended for demo-sized event logs.
- The relay calls the simulated sink while holding its claimed database transaction; a durable external publisher
  still must support at-least-once duplicate delivery by `event_id`.
- Sample data is append-only and re-running it does not reset or regenerate altered sample streams.

