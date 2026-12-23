# CQRS Payment Service Requirements

## Purpose

Build `cqrs-payments-service` as a Java 17+ and Spring Boot 3.x learning service that demonstrates strict CQRS,
transactional outbox processing, idempotent projections, optimistic concurrency, and keyset pagination. The service
uses Gradle with the Groovy DSL, PostgreSQL, Flyway, Micrometer, JUnit 5, and Testcontainers for integration tests.

The first deliverable is this architecture contract. Implementation must proceed through the four phases at the end
of this document, with a verification summary and approval gate after each phase.

## Decision

- **Problem:** A single mutable payment row and a directly published integration event can diverge when the database
  transaction commits but event publication fails, or vice versa. A shared read/write model also lets read traffic
  compete with payment commands and makes later read-model changes expensive.
- **Alternatives:** Synchronous event publication, poll a changed-at column without an outbox, event sourcing as the
  only source of truth, or a dedicated message broker from the beginning.
- **Chosen approach:** Store the current command-side payment in `write_model.payments`, append one full-state domain
  event to `write_model.outbox_events` in the same transaction, relay each event with row locking, and atomically
  upsert the projection in `read_model.payment_summary_view`.
- **Why:** PostgreSQL remains the only infrastructure dependency, while the design still teaches the transactional
  outbox, at-least-once delivery, idempotent consumers, strict read/write separation, retries, and recoverable
  projections.
- **Trade-off:** Outbox delivery and read-model availability are asynchronous. Clients receive `202 Accepted` and
  use the query URL to observe projected state.

## Scope

### In scope

- Payment authorization, capture, refund, and cancellation commands.
- Immutable money amounts represented as `long` minor units.
- Domain invariants, state transitions, optimistic concurrency, and durable idempotency.
- PostgreSQL Flyway migrations for separate `write_model` and `read_model` schemas.
- A transactional outbox with concurrent-safe claiming, exponential retry, and dead-letter state.
- A CQRS projector with duplicate and out-of-order event guards.
- Payment lookup and merchant list queries with keyset pagination.
- Structured JSON logs, health/metrics endpoints, and Micrometer outbox metrics.
- Unit and integration tests using JUnit 5 and Testcontainers.

### Out of scope

- Real card processing, PCI data, bank or gateway integration, and actual settlement.
- A separate message broker in the initial implementation.
- Authentication, authorization, multi-tenancy enforcement, rate limiting, and deployment manifests.
- A frontend application.
- Event sourcing: `write_model.payments` is the mutable command source of truth, while outbox payloads carry
  integration/projector snapshots.

## Non-negotiable Package Boundaries

The Java base package is `com.payments.cqrs`.

| Package | Allowed responsibility |
|---|---|
| `command.controller` | Bind and validate payment command requests; call only command services |
| `command.service` | Enforce idempotency, transactions, state changes, and write-model/outbox atomicity |
| `command.dto` | Immutable HTTP command requests and responses |
| `command.model` | `Payment` domain state, statuses, events, and invariants |
| `command.repository` | Access only `write_model` tables |
| `command.exceptions` | Command-specific domain and persistence failures |
| `query.controller` | Bind read requests; call only query services |
| `query.service` | Read-only query orchestration |
| `query.dto` | Immutable query and pagination responses |
| `query.model` | Read-side models and cursor values |
| `query.repository` | Access only `read_model` tables |
| `query.projector` | Idempotently update read models from outbox payloads |
| `query.exceptions` | Query-specific failures |
| `outbox` | Claim, retry, dispatch, and mark `write_model.outbox_events` |
| `common.config` | Jackson, observability, clock, and scheduling configuration |
| `common.exceptions` | Global RFC 7807 exception mapping |

Dependency rules:

1. `command` must never import `query.repository`, `query.model`, `query.dto`, or `query.projector`.
2. `query` must never mutate `write_model` tables.
3. `command` controllers never access repositories directly.
4. `outbox` is the composition boundary permitted to read/write outbox rows and call `PaymentEventProjector`.
5. `PaymentEventProjector` must not call a command repository or mutate `write_model`.
6. Read services use `@Transactional(readOnly = true)`.
7. Command state and outbox insertion share one `@Transactional` boundary.
8. All Java injection uses explicit constructors. No field injection.
9. HTTP DTOs are Java `record` types; persistence entities and records are not exposed directly.

An ArchUnit-style dependency test should later enforce the command/query boundary.

## System Architecture

```mermaid
flowchart LR
    Client["Command client"] -->|"POST /api/v1/commands/payments/**"| CC["Command Controller"]
    CC --> CS["Command Service"]
    CS --> Domain["Payment domain model"]
    CS --> WR["Write repositories"]

    subgraph PostgreSQL["PostgreSQL 16"]
        Payments[("write_model.payments")]
        Outbox[("write_model.outbox_events")]
        Summary[("read_model.payment_summary_view")]
    end

    WR -->|"payment + event in one transaction"| Payments
    WR --> Outbox

    Scheduler["OutboxRelayScheduler"] -->|"FOR UPDATE SKIP LOCKED"| Outbox
    Scheduler -->|"full-state payment event"| Projector["PaymentEventProjector"]
    Projector -->|"version-guarded upsert"| Summary
    Scheduler -->|"PUBLISHED / retry / DEAD_LETTER"| Outbox

    Reader["Query client"] -->|"GET /api/v1/queries/payments/**"| QC["Query Controller"]
    QC --> QS["Query Service"]
    QS --> QR["Query Repository"]
    QR -->|"read-only"| Summary

    Metrics["Micrometer / actuator"] --> Scheduler
    Metrics --> Outbox
```

## Command Write and Query Read Data Flow

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant CC as Command controller/service
    participant P as Payment aggregate
    participant W as write_model.payments
    participant O as write_model.outbox_events
    participant R as Outbox relay
    participant X as PaymentEventProjector
    participant V as read_model.payment_summary_view
    participant Q as Query API

    C->>CC: Command + idempotency key / expectedVersion
    CC->>W: Load by idempotency key or payment id
    CC->>P: Reconstruct and validate state transition
    CC->>W: UPDATE payment and increment version
    CC->>O: INSERT PENDING event with full post-command snapshot
    CC-->>C: 202 Accepted + id/version/Location

    R->>O: Claim due PENDING batch using FOR UPDATE SKIP LOCKED
    R->>X: Deliver event payload
    X->>V: INSERT ... ON CONFLICT ... DO UPDATE WHERE last_version < excluded.last_version
    R->>O: Mark PUBLISHED in same database transaction

    C->>Q: GET Location until desired version is visible
    Q->>V: Read projected payment
    Q-->>C: 200 OK or 404 Not Found
```

## Domain and Lifecycle

The command-side source of truth is `Payment`.

### Monetary model

- Request and domain amounts are `long` minor units named `amountCents`, `capturedCents`, or `refundedCents`.
- `amountCents > 0`.
- `capturedCents <= amountCents`.
- `refundedCents <= capturedCents`.
- Arithmetic must use checked `long` operations.
- The three-letter uppercase currency is immutable for the lifetime of a payment.

### States

```mermaid
stateDiagram-v2
    [*] --> AUTHORIZED: authorize
    AUTHORIZED --> CAPTURED: capture reaches authorized amount
    AUTHORIZED --> CANCELLED: cancel before capture
    CAPTURED --> PARTIALLY_REFUNDED: partial refund
    CAPTURED --> REFUNDED: full refund
    PARTIALLY_REFUNDED --> PARTIALLY_REFUNDED: additional partial refund
    PARTIALLY_REFUNDED --> REFUNDED: final refund
    AUTHORIZED --> AUTHORIZED: no duplicate logical change; API replays idempotent command
    CANCELLED --> CANCELLED: no duplicate logical change; API replays idempotent command
    REFUNDED --> [*]
    CANCELLED --> [*]
```

Required transition rules:

- `AUTHORIZED -> CAPTURED` for a full capture.
- `AUTHORIZED -> CANCELLED` for cancellation before any capture.
- `CAPTURED -> PARTIALLY_REFUNDED` when cumulative refund is below captured amount.
- `CAPTURED -> REFUNDED` when cumulative refund equals captured amount.
- `PARTIALLY_REFUNDED -> PARTIALLY_REFUNDED` or `REFUNDED` for another valid refund.
- A payment cannot be captured or cancelled after a terminal state.
- Partial captures are not required unless explicitly introduced in a later phase. The initial model records a full
  capture only, so `captured_cents` becomes `amount_cents`.
- A cancellation is valid only while `AUTHORIZED`; cancellation after capture is rejected.

### Idempotency

- `AuthorizePaymentRequest` is the creation command and must include `idempotencyKey`.
- `write_model.payments.idempotency_key` has a unique constraint.
- A retry with the same key and the same merchant/payment payload returns the existing payment and version.
- A retry that reuses the key with different immutable request data returns a conflict.
- The service performs the lookup before insertion and still handles a concurrent unique-constraint race by loading
  the winning row.
- Replaying a successful creation must not append another outbox row.
- Follow-up commands include `expectedVersion` for optimistic concurrency. The repository update includes both
  `WHERE id = ? AND version = ?`; zero updated rows map to a conflict unless the payment does not exist.
- Command-specific operation idempotency keys are optional for the initial contract; expected version protects
  duplicate writes by causing a stale replay to conflict.

## Database Contract

### `V1__init_schemas_and_write_model.sql`

Required schemas:

- `write_model`
- `read_model`

Required `write_model.payments` columns:

| Column | Type / constraint | Purpose |
|---|---|---|
| `id` | `UUID PRIMARY KEY` | Payment identifier |
| `merchant_id` | `VARCHAR(...) NOT NULL` | Merchant used by query lookup |
| `order_id` | `VARCHAR(...) NOT NULL` | External order reference |
| `idempotency_key` | `VARCHAR(...) NOT NULL UNIQUE` | Durable authorize retry key |
| `amount_cents` | `BIGINT NOT NULL CHECK (amount_cents > 0)` | Authorized amount |
| `captured_cents` | `BIGINT NOT NULL DEFAULT 0` | Captured amount |
| `refunded_cents` | `BIGINT NOT NULL DEFAULT 0` | Cumulative refunded amount |
| `currency` | `VARCHAR(3) NOT NULL` | Immutable ISO-style currency |
| `status` | `VARCHAR(...) NOT NULL` | Payment state |
| `version` | `BIGINT NOT NULL` | Optimistic concurrency version |
| `created_at` | `TIMESTAMPTZ NOT NULL` | Creation timestamp |
| `updated_at` | `TIMESTAMPTZ NOT NULL` | Last command timestamp |

Required amount checks include:

```sql
CHECK (captured_cents <= amount_cents)
CHECK (refunded_cents <= captured_cents)
```

Required `write_model.outbox_events` columns:

| Column | Type / constraint | Purpose |
|---|---|---|
| `id` | `UUID PRIMARY KEY` | Outbox row identifier |
| `aggregate_type` | `VARCHAR(...) NOT NULL` | Stable aggregate type, initially `Payment` |
| `aggregate_id` | `UUID NOT NULL` | Payment identifier |
| `event_type` | `VARCHAR(...) NOT NULL` | Domain event name |
| `aggregate_version` | `BIGINT NOT NULL` | Exact payment version carried by the event |
| `payload` | `JSONB NOT NULL` | Full post-command payment snapshot |
| `status` | `VARCHAR(...) NOT NULL` | `PENDING`, `PUBLISHED`, or `DEAD_LETTER` |
| `retry_count` | `INTEGER NOT NULL DEFAULT 0` | Failed delivery attempts |
| `next_attempt_at` | `TIMESTAMPTZ NOT NULL` | Earliest eligible retry |
| `created_at` | `TIMESTAMPTZ NOT NULL` | Enqueue timestamp |
| `published_at` | `TIMESTAMPTZ NULL` | Successful delivery timestamp |

Required indexes:

- A partial index for claim polling, for example:
  ```sql
  CREATE INDEX ix_outbox_pending
      ON write_model.outbox_events (next_attempt_at, created_at, id)
      WHERE status = 'PENDING';
  ```
- A unique constraint on `(aggregate_id, aggregate_version)` to prevent duplicate events for the same version.
- A merchant lookup index on `write_model.payments` only if a command path needs it; query paths use the read model.

### `V2__init_read_model.sql`

Required `read_model.payment_summary_view` columns:

| Column | Purpose |
|---|---|
| `payment_id` | Primary key copied from the write model |
| `merchant_id` | Merchant list key |
| `order_id` | External order reference |
| `amount_cents` | Authorized amount |
| `captured_cents` | Captured amount |
| `refunded_cents` | Refunded amount |
| `net_settled_cents` | Precomputed `captured_cents - refunded_cents` |
| `currency` | Payment currency |
| `status` | Current projected state |
| `last_event_type` | Most recent accepted event |
| `last_version` | Last accepted aggregate version |
| `created_at` | Original payment creation time |
| `updated_at` | Last accepted domain update |
| `projected_at` | Projection processing time |

Required merchant lookup index:

```sql
CREATE INDEX ix_payment_summary_merchant_cursor
    ON read_model.payment_summary_view (merchant_id, created_at DESC, payment_id DESC);
```

## Transactional Outbox

### Command transaction

Every state-changing command executes in one database transaction:

1. Load the payment (or claim its idempotency key for authorize).
2. Apply the domain operation and produce the new state and event.
3. Update `write_model.payments` with an optimistic `WHERE version = expectedVersion`.
4. Insert one `write_model.outbox_events` row with the post-command snapshot.
5. Commit both writes together.

No external event dispatch occurs before commit.

### Relay transaction

`OutboxRelayScheduler`:

1. Selects due `PENDING` rows using:
   `FOR UPDATE SKIP LOCKED`.
2. Claims at most the configured batch size.
3. Calls `PaymentEventProjector` for each row.
4. Marks successfully projected rows `PUBLISHED`.
5. On failure, increments `retry_count`, computes exponential backoff, and leaves the row `PENDING`.
6. Marks the row `DEAD_LETTER` when `retry_count` reaches `MAX_RETRIES`.
7. Keeps projection changes and the corresponding outbox status change in the same database transaction.

Backoff:

```text
delay = min(initialBackoff × 2^(retryCount - 1), maximumBackoff)
```

Defaults must be externalized in `application.yml`. The relay uses a configurable `Clock` so tests can verify retry
time deterministically.

## Idempotent Projection

The outbox payload is a full snapshot because a new projection may need to reconstruct the current state without
reading `write_model`.

The projector must use one atomic upsert:

```sql
INSERT INTO read_model.payment_summary_view (...)
VALUES (...)
ON CONFLICT (payment_id) DO UPDATE
SET
    merchant_id = EXCLUDED.merchant_id,
    order_id = EXCLUDED.order_id,
    amount_cents = EXCLUDED.amount_cents,
    captured_cents = EXCLUDED.captured_cents,
    refunded_cents = EXCLUDED.refunded_cents,
    net_settled_cents = EXCLUDED.net_settled_cents,
    currency = EXCLUDED.currency,
    status = EXCLUDED.status,
    last_event_type = EXCLUDED.last_event_type,
    last_version = EXCLUDED.last_version,
    created_at = EXCLUDED.created_at,
    updated_at = EXCLUDED.updated_at,
    projected_at = EXCLUDED.projected_at
WHERE read_model.payment_summary_view.last_version < EXCLUDED.last_version;
```

Consequences:

- Duplicate delivery of the same version performs no state overwrite.
- Out-of-order delivery of an older version cannot replace newer data.
- Newer events can still advance the projection when an older event fails or arrives later.
- Projection success and marking the outbox row `PUBLISHED` happen in one relay transaction.

## API Contract

Base paths:

- Commands: `/api/v1/commands/payments`
- Queries: `/api/v1/queries/payments`

Command endpoints:

| Operation | Method and path | Expected success |
|---|---|---|
| Authorize/create payment | `POST /api/v1/commands/payments/authorize` | `202 Accepted` |
| Capture | `POST /api/v1/commands/payments/{id}/capture` | `202 Accepted` |
| Refund | `POST /api/v1/commands/payments/{id}/refund` | `202 Accepted` |
| Cancel | `POST /api/v1/commands/payments/{id}/cancel` | `202 Accepted` |

All successful command responses contain:

- `paymentId`
- accepted aggregate `version`
- `status`
- `Location: /api/v1/queries/payments/{id}`

Query endpoints:

| Operation | Method and path |
|---|---|
| Get projected payment | `GET /api/v1/queries/payments/{id}` |
| List projected merchant payments | `GET /api/v1/queries/payments?merchantId=...&limit=...&cursor=...` |

Detailed request fields, response bodies, errors, cursor rules, and database flows are defined in
[api-details.md](./api-details.md).

## Observability

Structured JSON logging must include, when available:

- `timestamp`
- `level`
- `logger`
- `message`
- `traceId` and `spanId`
- `paymentId`
- `merchantId`
- `aggregateVersion`
- `outboxId`
- `eventType`
- `retryCount`

Secrets and full sensitive payloads must not be logged.

Micrometer requirements:

| Meter | Type | Meaning |
|---|---|---|
| `outbox.pending.count` | Gauge | Number of `PENDING` rows |
| `outbox.dead_letter.count` | Gauge | Number of `DEAD_LETTER` rows |
| `outbox.lag.seconds` | Gauge | Seconds from oldest pending `created_at` to the current observation time |

Actuator must expose `health`, `info`, and `prometheus` endpoints, with the database contributor included in health.

## Error Contract

All errors are RFC 7807 `ProblemDetail` responses with:

- `type`
- `title`
- `status`
- `detail`
- `instance`
- stable application `code`
- `correlationId`
- optional validation field errors

Expected mappings:

| Condition | HTTP status | Code |
|---|---|---|
| Invalid request body | `400` | `REQUEST_VALIDATION_FAILED` |
| Payment not found | `404` | `PAYMENT_NOT_FOUND` |
| Stale expected version | `409` | `OPTIMISTIC_CONCURRENCY_CONFLICT` |
| Reused idempotency key with different immutable payload | `409` | `IDEMPOTENCY_CONFLICT` |
| Invalid payment state or amount invariant | `422` | `PAYMENT_DOMAIN_VIOLATION` |
| Unexpected persistence or server failure | `500` | `INTERNAL_ERROR` |

## Testing Contract

### Domain unit tests

- Reject non-positive amounts.
- Reject capture above authorized amount.
- Reject refunds above captured amount.
- Reject invalid state transitions and cancellation after capture.
- Verify valid status transitions and event versions.

### Command integration tests

- A new authorize command creates one payment and one outbox row.
- Replaying the same key and payload returns the existing version and does not add an outbox row.
- Reusing the key with different immutable data returns conflict.
- A concurrent/stale `expectedVersion` causes conflict without mutation.
- Payment writes and outbox writes roll back together on a simulated failure.

### Relay and projection integration tests

- Due rows are claimed and reach `PUBLISHED`.
- `FOR UPDATE SKIP LOCKED` allows a second worker to skip rows locked by the first.
- Projection is visible only from `read_model.payment_summary_view`.
- Duplicate event delivery does not change the projection.
- An older event cannot overwrite a newer version.
- Failures apply exponential backoff.
- A row becomes `DEAD_LETTER` at `MAX_RETRIES`.

### Package architecture test

- Verify command code never imports query repository/model/projector packages.
- Verify query code never references write-model tables.
- Verify controllers depend on services, not repositories.

## Phased Implementation Plan

Each phase must end with a concise summary, changed files, verification commands, expected results, and any known
gaps. Do not start the next phase until the current phase has been reviewed.

### Phase 1: Scaffolding and database

- Gradle Groovy DSL with Java 17+ and Spring Boot 3.x.
- Root `@SpringBootApplication`.
- `application.yml`.
- Docker Compose PostgreSQL.
- Flyway `V1__init_schemas_and_write_model.sql`.
- Flyway `V2__init_read_model.sql`.
- Verify Gradle loads, migrations apply, and both schemas exist.

### Phase 2: Command side

- Command packages, domain model, invariants, DTOs, repositories, service, controller, and exceptions.
- Global RFC 7807 handler and command-side logging.
- Verify domain tests and command integration tests.

### Phase 3: Outbox, query, and observability

- Outbox relay and dispatcher.
- `PaymentEventProjector`.
- Query repository, service, controller, and keyset pagination.
- Retry/dead-letter behavior.
- Micrometer gauges and structured JSON logs.
- Verify relay behavior, projection guards, metrics, and query endpoints.

### Phase 4: Complete integration tests

- Testcontainers suites for invariants, idempotency, outbox relay, duplicate/out-of-order projection, package
  boundaries, and rollback atomicity.
- Run the focused and full Gradle test suites.

