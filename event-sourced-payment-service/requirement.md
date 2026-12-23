# Event-Sourced Payment Service Requirements

Event-Sourced Payment Service is a full-stack learning application for event sourcing, optimistic concurrency,
transactional outbox delivery, CQRS projections, retry behavior, aggregate time travel, and operational replay. The
implementation must be delivered in five independently verifiable phases. This document defines the implementation
and deployment contract; it does not require application code to be written before each phase gate is reached.

## Decision: problem / alternatives / chosen approach

- **Problem:** A mutable payment row cannot explain how a payment reached its current state, cannot safely reproduce
  past state, and can create a dual-write gap between database changes and downstream publication.
- **Alternatives:** CRUD with audit columns, change-data capture without an explicit outbox, or a fully event-driven
  system with an external broker as the source of truth.
- **Chosen approach:** Store immutable payment events in PostgreSQL as the command-side source of truth, commit the
  event and outbox rows atomically, asynchronously publish the outbox through an idempotent dispatcher, and build
  replaceable CQRS read models by replaying the ordered event log.
- **Intentional constraint:** A single Spring Boot service and one PostgreSQL database keep the project runnable and
  teach the patterns without introducing Kafka, Temporal, or a cloud broker as a prerequisite.
- **Production direction:** Replace the simulated downstream dispatcher with an actual idempotent sink and add
  managed PostgreSQL, observability, secrets management, backups, and independently scalable relay/projector workers.

## Scope and non-goals

### In scope

- Payment command lifecycle from initiation through authorization, capture, refund, and cancellation.
- Append-only event persistence with optimistic concurrency and idempotent payment initiation.
- Atomic event-store and outbox writes.
- Scheduled and manually triggered outbox delivery with retry and failure visibility.
- Ordered, idempotent CQRS projection polling and full rebuild.
- Time-travel aggregate rehydration to a requested version.
- React visualizer for commands, event history, outbox state, projections, and settlement reporting.
- Local Docker Compose deployment and a documented production-style deployment plan.
- Focused unit, repository, service, integration, and frontend tests.

### Out of scope

- Real card processing, PCI data, bank integrations, payment gateway credentials, or monetary settlement.
- A production message broker during the first five phases.
- Authentication and multi-tenancy. If added later, authorization must be enforced by the backend, not only by the UI.
- Event deletion or mutation. Corrections are modeled as new domain events.
- Distributed transactions across PostgreSQL and an external broker.

## Technology and ports

| Component | Required technology | Host port |
|---|---|---:|
| Backend | Java 21, Spring Boot 3.5+, Gradle Groovy DSL | `8080` |
| PostgreSQL | PostgreSQL 16 | `5432` |
| Frontend | React 18+, Vite, TypeScript, Tailwind CSS | `5173` |
| Backend in container | Spring Boot container | Internal `8080` |
| Swagger UI | springdoc OpenAPI | `http://localhost:8080/swagger-ui/index.html` |

This demo uses the standard Spring Boot, Vite, and PostgreSQL ports `8080`, `5173`, and `5432`. Other repository demos
that use the same ports must not run concurrently with it.

## Repository layout

The completed demo must be self-contained under `event-sourced-payment-service/`.

```text
event-sourced-payment-service/
|-- backend/
|   |-- src/main/java/com/example/eventsourcedpayment/
|   |   |-- controller/
|   |   |-- dto/
|   |   |-- service/
|   |   |-- repository/
|   |   |-- model/
|   |   `-- exceptions/
|   |-- src/main/resources/
|   |   |-- db/migration/
|   |   |   |-- V1__init_event_store.sql
|   |   |   |-- V2__init_outbox_and_checkpoints.sql
|   |   |   `-- V3__init_read_projections.sql
|   |   `-- application.yml
|   |-- src/test/
|   |-- build.gradle
|   `-- settings.gradle
|-- frontend/
|   |-- src/
|   |-- package.json
|   `-- vite.config.ts
|-- docker-compose.yml
|-- README.md
|-- requirement.md
`-- CHANGELOG.md
```

Rules:

- Controllers bind HTTP requests and call services only.
- Services own business rules, transactions, aggregate rehydration, relay behavior, and projection orchestration.
- Repositories contain PostgreSQL access through `JdbcTemplate`; they do not contain domain state transitions.
- Domain aggregate and event records live in `model/`; they must not depend on Spring web annotations.
- DTOs crossing HTTP boundaries are immutable Java `record` types.
- API DTOs must never expose repository rows or persistence entities directly.
- All public classes and methods require Javadoc. REST methods require OpenAPI `@Operation` and `@ApiResponse`
  annotations; request and response record fields use `@Schema`.
- Use constructor injection, `@Slf4j`, Jakarta Validation, four-space indentation, and no field injection.
- Package layout must remain technical as explicitly requested by this project: `controller`, `service`, `repository`,
  `model`, `dto`, and `exceptions`.

## Architecture

### Logical component architecture

```mermaid
flowchart LR
    Browser["React visualizer :5173"] -->|"HTTP /api"| API["Spring Boot :8080"]

    subgraph CommandSide["Command side"]
        CommandController["Command and query controllers"]
        CommandService["Payment command service"]
        Aggregate["PaymentIntent aggregate"]
        EventStore["Postgres event repository"]
        OutboxRepo["Outbox repository"]
    end

    subgraph Data["PostgreSQL 16"]
        Events[("event_store<br/>immutable source of truth")]
        Outbox[("outbox_events<br/>transactional delivery queue")]
        Checkpoint[("projection_checkpoint")]
        Summary[("payment_summary_view")]
        Timeline[("payment_audit_timeline")]
        Ledger[("daily_settlement_ledger")]
    end

    subgraph Workers["Asynchronous workers"]
        Relay["Outbox relay<br/>scheduled + manual"]
        Sink["Simulated downstream dispatcher"]
        Projector["CQRS projector"]
    end

    API --> CommandController --> CommandService
    CommandService --> Aggregate
    CommandService --> EventStore
    CommandService --> OutboxRepo
    EventStore --> Events
    OutboxRepo --> Outbox
    Outbox --> Relay --> Sink
    Events --> Projector
    Projector --> Checkpoint
    Projector --> Summary
    Projector --> Timeline
    Projector --> Ledger
```

### Command consistency boundary

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant API as Payment service
    participant Store as event_store
    participant Outbox as outbox_events

    Client->>API: Command + expected aggregate version
    API->>Store: Load ordered events
    API->>API: Rehydrate PaymentIntent
    API->>API: Validate state and money invariants
    API->>Store: BEGIN transaction
    API->>Store: INSERT next-version domain event
    API->>Outbox: INSERT corresponding outbox row
    alt unique aggregate version is available
        Store-->>API: Event committed
        Outbox-->>API: Outbox committed
        API->>Store: COMMIT
        API-->>Client: 2xx response
    else duplicate aggregate version
        Store-->>API: unique constraint violation
        API->>Store: ROLLBACK event and outbox
        API-->>Client: 409 Conflict
    end
```

The event append and outbox insert must share the same Spring `@Transactional` boundary. Neither row may be committed
without the other. Outbox delivery and projection processing occur after commit and are not part of the command
transaction.

### Read-side flow

```mermaid
flowchart LR
    E[("event_store")] -->|"global_position > checkpoint"| P["CQRS projector"]
    P --> S[("payment_summary_view")]
    P --> T[("payment_audit_timeline")]
    P --> L[("daily_settlement_ledger")]
    P --> C[("projection_checkpoint")]
```

The projector must process events in ascending `global_position`, apply a whole batch transactionally, and advance the
checkpoint only after all three read models succeed. Timeline insertion is deduplicated by `event_id`.

## Event model

### Domain state

`PaymentIntent` contains, at minimum:

| Field | Meaning |
|---|---|
| `paymentId` | Aggregate identifier |
| `orderId` | Source order identifier |
| `status` | Current aggregate state |
| `amount` | Initiated payment amount |
| `currency` | ISO 4217-style three-letter currency |
| `authorizedAmount` | Cumulative authorized amount |
| `capturedAmount` | Cumulative captured amount |
| `refundedAmount` | Cumulative refunded amount |
| `authorizationExpiresAt` | Expiration time of the authorization |
| `idempotencyKey` | Initiation idempotency key |
| `version` | Last applied aggregate version |

Initial status values are not pre-created. Rehydration starts from an empty aggregate and only `PaymentInitiated` can
create it.

### Sealed event contract

The event hierarchy must be a sealed `PaymentEvent` interface with the exact semantic event records below:

| Event | Required fields |
|---|---|
| `PaymentInitiated` | `eventId`, `paymentId`, `orderId`, `amount`, `currency`, `idempotencyKey`, `occurredAt` |
| `PaymentAuthorized` | `eventId`, `paymentId`, `authorizationRef`, `authorizedAmount`, `expiresAt`, `occurredAt` |
| `PaymentAuthorizationFailed` | `eventId`, `paymentId`, `declineCode`, `reason`, `occurredAt` |
| `PaymentCaptured` | `eventId`, `paymentId`, `captureRef`, `capturedAmount`, `occurredAt` |
| `PaymentRefunded` | `eventId`, `paymentId`, `refundRef`, `refundedAmount`, `reason`, `occurredAt` |
| `PaymentCancelled` | `eventId`, `paymentId`, `reason`, `occurredAt` |

Event records are immutable. Event names and stored `event_type` values must be stable because projections and replay
depend on them. Jackson type metadata or an explicit mapping from `event_type` to Java type is acceptable, but the
mapping must reject unknown event types explicitly.

### Monetary representation

- Monetary values must use `BigDecimal`, never binary floating point.
- Initiation amount, authorization amount, capture amount, and refund amount must be strictly positive.
- Currency is normalized consistently, must contain three uppercase alphabetic characters, and must match the
  aggregate currency for subsequent commands.
- Numeric JSON must retain decimal precision. Database monetary projection columns use `NUMERIC(19, 2)` unless a
  documented currency-specific scale is introduced.
- Arithmetic must reject values beyond the accepted precision and scale with a validation problem response.

## Domain invariants

All invariants are enforced in the aggregate/service before persistence and covered by unit tests.

### Allowed lifecycle transitions

```mermaid
stateDiagram-v2
    [*] --> INITIATED: PaymentInitiated
    INITIATED --> AUTHORIZED: PaymentAuthorized
    INITIATED --> AUTHORIZATION_FAILED: PaymentAuthorizationFailed
    INITIATED --> CANCELLED: PaymentCancelled
    AUTHORIZED --> CAPTURED: PaymentCaptured
    AUTHORIZED --> CANCELLED: PaymentCancelled
    CAPTURED --> PARTIALLY_REFUNDED: PaymentRefunded<br/>(partial)
    CAPTURED --> REFUNDED: PaymentRefunded<br/>(full)
    PARTIALLY_REFUNDED --> PARTIALLY_REFUNDED: PaymentRefunded<br/>(still below captured)
    PARTIALLY_REFUNDED --> REFUNDED: PaymentRefunded<br/>(equals captured)
    AUTHORIZATION_FAILED --> AUTHORIZATION_FAILED
    CANCELLED --> CANCELLED
    REFUNDED --> REFUNDED
```

The diagram shows terminal invalid command targets as unchanged state; commands against terminal states must throw
an invariant exception rather than appending an event.

Rules:

1. Authorize or fail authorization is valid only from `INITIATED`.
2. Capture is valid only from `AUTHORIZED` and before `authorizationExpiresAt`.
3. Cancellation is valid only from `INITIATED` or `AUTHORIZED`.
4. Refund is valid only from `CAPTURED` or `PARTIALLY_REFUNDED`.
5. Captures and refunds do not transition back to an earlier state.
6. Aggregate `capturedAmount + newCaptureAmount` must not exceed `authorizedAmount`.
7. Aggregate `refundedAmount + newRefundAmount` must not exceed `capturedAmount`.
8. Every authorization, capture, and refund amount must be positive.
9. Currency must match the original aggregate currency.
10. An expired authorization cannot be captured even if the current state remains `AUTHORIZED`.
11. Rehydration must process events in `aggregate_version` order and derive state only from those events.
12. `PaymentInitiated` with an existing `idempotencyKey` returns the existing payment and does not append any row.
13. Event IDs must be stable and unique.

Partial capture is supported, but no state named `PARTIALLY_CAPTURED` is required. A `CAPTURED` payment may receive
another valid capture while aggregate status remains `CAPTURED`, as long as it has not expired and the cumulative
ceiling is respected. The UI and read model expose cumulative captured value.

## Persistence specification

### `event_store`

Migration: `V1__init_event_store.sql`.

| Column | Type | Constraint / use |
|---|---|---|
| `global_position` | `BIGSERIAL` | Primary key; global append ordering |
| `event_id` | `UUID` | Not null and unique |
| `aggregate_type` | `TEXT` | `PaymentIntent` |
| `aggregate_id` | `UUID` | Aggregate identifier |
| `aggregate_version` | `BIGINT` | Strictly positive aggregate sequence |
| `event_type` | `TEXT` | Stable event name |
| `event_data` | `JSONB` | Complete immutable event payload |
| `metadata` | `JSONB` | Correlation, causation, actor, command, schema version |
| `occurred_at` | `TIMESTAMPTZ` | Domain event timestamp |

Required indexes and constraints:

- `UNIQUE (aggregate_id, aggregate_version)` named `uq_aggregate_version`.
- `UNIQUE (event_id)` named `uq_event_store_event_id`.
- Index on `(aggregate_type, aggregate_id, aggregate_version)`.
- Index on `global_position` is implied by the primary key.
- A trigger or restrictive privilege model must prevent `UPDATE` and `DELETE`; the application must never mutate event
  rows. A database comment must identify the table as append-only.

### `outbox_events`

Migration: `V2__init_outbox_and_checkpoints.sql`.

| Column | Type | Constraint / use |
|---|---|---|
| `outbox_id` | `UUID` | Primary key |
| `event_id` | `UUID` | Unique; downstream idempotency key |
| `aggregate_id` | `UUID` | Aggregate correlation |
| `event_type` | `TEXT` | Published event name |
| `payload` | `JSONB` | Complete event payload |
| `status` | `TEXT` | `PENDING`, `PUBLISHED`, or `FAILED` with a database check |
| `retry_count` | `INT` | Starts at zero; cannot be negative |
| `next_attempt_at` | `TIMESTAMPTZ` | Earliest retry time |
| `published_at` | `TIMESTAMPTZ` | Set only on success |
| `last_error` | `TEXT` | Most recent failure summary, nullable |
| `created_at` | `TIMESTAMPTZ` | Initial enqueue timestamp |

Required indexes:

- Unique `event_id`.
- Index for relay polling `(status, next_attempt_at, created_at)`.
- No table-level foreign key to `event_store.event_id` is required, but writes must only originate from a committed
  domain-event transaction.

### `projection_checkpoint`

Migration: `V2__init_outbox_and_checkpoints.sql`.

| Column | Type | Constraint / use |
|---|---|---|
| `projector_name` | `TEXT` | Primary key |
| `last_global_position` | `BIGINT` | Zero or a committed event-store position |
| `updated_at` | `TIMESTAMPTZ` | Last checkpoint update |

Seed one row for `payment-projector` at position `0`. The checkpoint advances only in the same transaction as the
associated projection batch.

### Idempotency storage

Idempotent initiation must be database-enforced. Use either a dedicated `payment_idempotency` table in V1 or a
persisted initiation lookup with a unique idempotency key. The chosen design must atomically link
`idempotencyKey` to `payment_id` in the initiation transaction.

Recommended shape:

| Column | Type | Constraint |
|---|---|---|
| `idempotency_key` | `TEXT` | Primary key |
| `payment_id` | `UUID` | Unique, not null |
| `created_at` | `TIMESTAMPTZ` | Not null |

The repository must handle concurrent duplicate initiation by loading or returning the first committed mapping, never
by relying only on an application-memory map.

### Read projections

Migration: `V3__init_read_projections.sql`.

#### `payment_summary_view`

| Column | Type |
|---|---|
| `payment_id` | `UUID PRIMARY KEY` |
| `order_id` | `TEXT` |
| `status` | `TEXT` |
| `currency` | `VARCHAR(3)` |
| `authorized_amount` | `NUMERIC(19,2)` |
| `captured_amount` | `NUMERIC(19,2)` |
| `refunded_amount` | `NUMERIC(19,2)` |
| `current_version` | `BIGINT` |
| `updated_at` | `TIMESTAMPTZ` |

#### `payment_audit_timeline`

| Column | Type |
|---|---|
| `event_id` | `UUID PRIMARY KEY` |
| `payment_id` | `UUID` |
| `sequence_no` | `BIGINT` |
| `event_type` | `TEXT` |
| `summary` | `TEXT` |
| `actor_or_ref` | `TEXT` |
| `occurred_at` | `TIMESTAMPTZ` |

Require `UNIQUE (payment_id, sequence_no)`, index `(payment_id, sequence_no)`, and `event_id` conflict-ignore behavior.

#### `daily_settlement_ledger`

| Column | Type |
|---|---|
| `settlement_date` | `DATE` |
| `currency` | `VARCHAR(3)` |
| `gross_captured` | `NUMERIC(19,2)` |
| `total_refunded` | `NUMERIC(19,2)` |
| `net_settled` | `NUMERIC(19,2)` |

Primary key: `(settlement_date, currency)`.

Ledger values are driven only by `PaymentCaptured` and `PaymentRefunded` events. Projection handling must be idempotent
and transactionally consistent. A replay that encounters an already applied event must not double-count it; using a
deduplicating applied-event table or the unique audit timeline row plus transaction ordering is required.

## Rehydration

`PostgresEventStore` loads events for an aggregate by ascending `aggregate_version`. `PaymentIntent.rehydrate(...)` folds
events without making repository or clock calls.

Time travel:

- `GET /api/payments/{paymentId}/rehydrate?toVersion=N` returns reconstructed state after version `N`.
- `N` must be positive and no greater than the aggregate's current version.
- The endpoint returns `currentVersion`, `requestedVersion`, state, balances, expiration, and the applied event types.
- Rehydration never writes to the event store or read model.
- Unknown payment and invalid version conditions return `404` and `422`, respectively.

Tests must verify that reconstructing the full history produces the same state as applying current commands, and that
reconstructing to every historical version yields the expected lifecycle state.

## Command and service contract

### Idempotency and concurrency

- `POST /api/payments` requires an idempotency key in the request body or `Idempotency-Key` header. Choose one
  documented mechanism and reject an inconsistent duplicate.
- A duplicate initiation with the same key returns the existing payment response with `200 OK`; it does not append an
  event and does not create a duplicate outbox row.
- Reusing an idempotency key with a different initiation payload returns `409 Conflict` or `422 Unprocessable Entity`
  with an explicit idempotency conflict problem.
- Mutating commands accept a required `expectedVersion`.
- A unique constraint violation on `(aggregate_id, aggregate_version)` maps to RFC 7807 HTTP `409 Conflict`.
- Controllers must not translate database exceptions directly; a repository/service boundary maps concurrency failures
  to `OptimisticConcurrencyException`.

### REST endpoints

| Method | Path | Purpose | Success |
|---|---|---|---:|
| `POST` | `/api/payments` | Initiate or return idempotent existing payment | `201` new, `200` existing |
| `POST` | `/api/payments/{paymentId}/authorize` | Authorize or simulate decline | `200` |
| `POST` | `/api/payments/{paymentId}/capture` | Capture all or part of authorized amount | `200` |
| `POST` | `/api/payments/{paymentId}/refund` | Refund all or part of captured amount | `200` |
| `POST` | `/api/payments/{paymentId}/cancel` | Cancel an initiated or authorized payment | `200` |
| `GET` | `/api/payments` | List/read projected payment summaries | `200` |
| `GET` | `/api/payments/{paymentId}` | Read one projected payment summary | `200` |
| `GET` | `/api/payments/{paymentId}/events` | Read raw immutable events | `200` |
| `GET` | `/api/payments/{paymentId}/timeline` | Read human-readable projected timeline | `200` |
| `GET` | `/api/payments/{paymentId}/rehydrate` | Rehydrate to `toVersion` or latest | `200` |
| `GET` | `/api/ledger/daily` | List settlement ledger, optionally date-filtered | `200` |
| `GET` | `/api/admin/outbox` | List outbox rows, optionally filtered by status | `200` |
| `POST` | `/api/admin/outbox/relay-now` | Trigger one immediate relay batch | `202` or `200` |
| `POST` | `/api/admin/outbox/simulate-failure` | Enable/disable simulated downstream failure | `200` |
| `POST` | `/api/admin/projections/rebuild` | Rebuild all read projections | `202` |
| `GET` | `/api/admin/projections/checkpoint` | Read projector checkpoint state | `200` |
| `POST` | `/api/admin/seed` | Create optional demonstration lifecycle data | `202` or `200` |

Request records must use `@NotNull`, `@NotBlank`, positive decimal validation, and size constraints. Suggested commands:

| Command | Fields beyond path |
|---|---|
| Initiate | `orderId`, `amount`, `currency`, `idempotencyKey` |
| Authorize | `expectedVersion`, `authorizationRef`, `authorizedAmount`, `expiresAt`, `simulateDecline`, `declineCode`, `reason`, optional `currency` |
| Capture | `expectedVersion`, `captureRef`, `capturedAmount`, `currency` |
| Refund | `expectedVersion`, `refundRef`, `refundedAmount`, `currency`, `reason` |
| Cancel | `expectedVersion`, `reason` |

All command response records contain the payment identifier and resulting aggregate version/status. They may include
the full rehydrated view to reduce UI round trips.

### Failure responses

Use RFC 7807 `ProblemDetail` with `application/problem+json`.

| Condition | HTTP status |
|---|---:|
| Request validation error | `400` |
| Domain invariant violation | `422` |
| Payment/event/outbox resource not found | `404` |
| Optimistic concurrency or idempotency-key reuse conflict | `409` |
| Relay or projection infrastructure failure | `500` or `503` |
| Unexpected exception | `500` with no internal stack trace |

`ProblemDetail` must include a stable `code`, human-readable `detail`, request path, and correlation identifier.
Invalid expected versions caused by a stale caller use `409`, while malformed values use `400`.

## Transactional outbox

### Write atomicity

For each newly appended domain event:

1. Insert `event_store`.
2. Insert `outbox_events` with the same `event_id`, event type, payload, and aggregate identifier.
3. Commit both rows in one transaction.

No relay operation may occur inside the command transaction. A published notification is never the authoritative
payment state.

### Relay behavior

The relay:

- Polls on a configurable schedule and exposes a manual `relay-now` endpoint.
- Claims pending and due rows with `FOR UPDATE SKIP LOCKED` or an equivalent safe batch claim.
- Publishes batches to an injectable `EventDispatcher`/sink interface.
- Uses event ID as the sink idempotency key.
- Marks success as `PUBLISHED` and sets `published_at` in a transaction.
- On transient failure, increments `retry_count`, stores `last_error`, sets `next_attempt_at`, and leaves status
  `PENDING` when another attempt remains.
- Marks the row `FAILED` when retry count reaches the configured maximum.
- Must not delete outbox history.

Default configuration:

| Property | Default |
|---|---:|
| Relay interval | 1 second for local demos |
| Batch size | 20 |
| Maximum attempts | 5 |
| Retry strategy | Exponential, starting at 1 second |
| Failure simulation | Disabled |

The configured maximum must be interpreted consistently as total attempts or retries; this choice must be documented
and tested. Recommended approach: `retry_count` counts failed delivery attempts, and `FAILED` begins when failed
attempt count reaches `maxAttempts`.

### Failure simulation

The admin toggle enables one of:

- Fail the next `N` deliveries.
- Fail deliveries for event type `X`.
- Fail until explicitly disabled.

The UI only needs a boolean "fail downstream" mode, but the backend request may include an optional number of
failures. Simulated failures must follow the same retry state machine as real downstream errors.

### At-least-once contract

The sink and all future consumers must treat delivery as at-least-once and deduplicate by `event_id`. The simulated
sink maintains a bounded, inspectable deduplication record or logs duplicate delivery without applying twice.

## CQRS projector

### Processing rules

The projector:

1. Locks or coordinates its checkpoint to prevent competing projectors for the same name.
2. Reads a bounded batch with `global_position > last_global_position`, ordered ascending.
3. Applies all rows in one projection transaction.
4. Upserts the summary, inserts the audit row idempotently, and adjusts the daily ledger as needed.
5. Advances `last_global_position` to the final processed position.
6. Commits checkpoint and projections together.

The scheduled poll interval is configurable and starts at one second for local observation. A manual rebuild runs
synchronously in a locked maintenance operation or as an explicitly tracked job; it cannot interleave with the live
projector.

### Rebuild

`POST /api/admin/projections/rebuild` must:

1. Acquire a rebuild lock/process coordination flag.
2. Reset the checkpoint to zero.
3. Truncate only the three projection tables.
4. Replay every event from global position one.
5. Advance the checkpoint after each successful batch.
6. Fail visibly if replay is interrupted, leaving a consistent completed subset and allowing rebuild/retry.

Read endpoints may observe an in-progress rebuild. The UI must show a "rebuilding" indicator when supported. Rebuild
is maintenance functionality and does not modify the immutable event store or outbox.

### Timeline summaries

Each audit summary is deterministic from the event data, for example:

- `Payment initiated for order <orderId> with 100.00 USD`
- `Authorized by <authorizationRef> for 80.00 USD`
- `Authorization declined: <declineCode>`
- `Captured 40.00 USD with <captureRef>`
- `Refunded 10.00 USD because <reason>`
- `Cancelled because <reason>`

Sensitive data must not enter summaries or metadata.

## Frontend requirements

The frontend is a single React + Vite + TypeScript application styled with Tailwind CSS. It must use the backend REST
API through a configurable `VITE_API_URL` and a Vite development proxy. It must not implement domain decisions that
replace server validation.

### Dashboard areas

1. **Command and Control Panel**
   - Initiate payment.
   - Authorize, simulate decline, partially/fully capture, partially/fully refund, and cancel.
   - Allow the expected version to be entered or selected.
   - Show RFC 7807 `409` conflicts and `422` invariant errors in persistent error banners.
   - Disable logically unavailable controls based on the displayed state without omitting server validation.

2. **Payment Summary and Time-Travel Inspector**
   - Table backed by `GET /api/payments`.
   - Select a payment to load raw events, timeline, and aggregate details.
   - Display a vertical ordered event stream with expandable raw JSON.
   - Provide a version slider or selector from 1 through current version.
   - Show reconstructed state returned by the rehydration endpoint at the selected version.

3. **Outbox Monitor**
   - Display counts and rows for `PENDING`, `PUBLISHED`, and `FAILED`.
   - Show event ID, event type, status, retry count, next attempt, last error, and published timestamp.
   - Toggle failure simulation and run relay immediately.
   - Poll at a configurable cadence without causing overlapping fetches.

4. **Settlement and Projection Controls**
   - Display the daily settlement ledger.
   - Display checkpoint and latest event global position when available.
   - Rebuild projections with confirmation.
   - Display rebuild progress or busy state and reload query data after completion.

5. **Seed controls**
   - Provide an optional button to invoke the sample-data endpoint.
   - Seed must be safe to invoke more than once or clearly report a conflict.

### Frontend behavior

- Use `fetch` or Axios consistently.
- Present loading, empty, error, and stale-data states.
- Abort or ignore stale requests when selections change.
- Use accessible labels, focus states, status alerts, and keyboard-operable controls.
- Format money using `currency` metadata and avoid converting API decimal strings to floating point.
- Add focused Vitest tests for command error rendering, event/version selection, outbox status filtering, and API
  response mapping.
- `npm run build` is a required TypeScript and Vite gate.

## Sample-data requirements

The optional seeder must create deterministic examples covering:

| Sample | Desired final state |
|---|---|
| Initiated only | `INITIATED` |
| Authorized | `AUTHORIZED` |
| Captured | `CAPTURED` |
| Partially refunded | `PARTIALLY_REFUNDED` |
| Cancelled before authorization | `CANCELLED` |
| Failed authorization | `AUTHORIZATION_FAILED` |

Seeder data must use stable idempotency keys. Re-running it must not create duplicate aggregates. Amounts should
demonstrate partial capture and refund without using sensitive payment details.

## Phase-wise implementation plan

Each phase is a complete vertical milestone. Do not implement later phases as unverified placeholders while an earlier
gate is failing.

```mermaid
flowchart LR
    P1["Phase 1<br/>Infrastructure and domain"] --> P2["Phase 2<br/>Event store and commands"]
    P2 --> P3["Phase 3<br/>Outbox and CQRS"]
    P3 --> P4["Phase 4<br/>React visualizer"]
    P4 --> P5["Phase 5<br/>Seed, polish, documentation"]
```

### Phase 1 — Infrastructure, Flyway, and domain core

**Deliverables:**

- Standalone `backend/` Gradle Groovy project and Java 21 toolchain.
- PostgreSQL 16 Docker Compose service with health check and volume.
- Flyway V1, V2, and V3 schemas.
- Exact package skeleton.
- Sealed event records, status enums, `PaymentIntent`, event fold/rehydration, and immutable command decisions.
- Unit tests for every transition, invalid state, amount boundary, currency mismatch, expiration, refund ceiling, and
  capture ceiling.

**Verification gate:**

```bash
cd event-sourced-payment-service
docker compose up -d postgres
cd backend
./gradlew clean test
```

Expected:

- Flyway migrations can initialize an empty database.
- Domain tests pass without requiring the frontend or relay.
- No repository or infrastructure package is required to test aggregate rules.

### Phase 2 — Atomic event store, outbox write, and command API

**Deliverables:**

- `PostgresEventStore`, aggregate loading, event serialization, and idempotency repository.
- `OutboxRepository`.
- One service transaction for event and outbox inserts.
- Optimistic concurrency mapping to `409`.
- Five command endpoints and RFC 7807 exception handler.
- Integration/service tests using real PostgreSQL or Testcontainers.

**Verification gate:**

```bash
cd event-sourced-payment-service/backend
./gradlew test
./gradlew bootRun
```

Required proof:

- One event and one outbox row exist after a successful command.
- A simulated persistence error commits neither event nor outbox.
- Stale `expectedVersion` returns `409` and appends nothing.
- Duplicate initiation returns the same payment and creates no new event/outbox rows.

### Phase 3 — Relay, CQRS projections, replay, and queries

**Deliverables:**

- Scheduled relay, safe claims, manual relay endpoint, retries, terminal failure, and simulated downstream failure.
- Query repositories and endpoint implementations.
- Projection poller, checkpoint, idempotent event application, timeline, ledger, and rebuild.
- Time-travel response.
- End-to-end relay/projection test coverage.

**Verification gate:**

```bash
cd event-sourced-payment-service/backend
./gradlew test
```

Required proof:

- Failure toggle creates retry history and recovers to `PUBLISHED` when disabled.
- Repeated sink/projector delivery does not duplicate side effects or ledger totals.
- `toVersion` returns the correct historical status and balances.
- Projection rebuild reconstructs the same summaries, timeline, and ledger from the event store.
- Rebuild and normal projection polling cannot update the same checkpoint concurrently.

### Phase 4 — React visualizer

**Deliverables:**

- React, Vite, TypeScript, and Tailwind skeleton.
- Command panel, summary table, event stream, rehydration slider, outbox monitor, ledger, and projection controls.
- Typed API client and explicit UI error mappings.
- Vitest tests for key state transitions and error display.

**Verification gate:**

```bash
cd event-sourced-payment-service/frontend
npm install
npm test
npm run build
npm run dev
```

Expected:

- Frontend runs on `5173` and reaches backend `8080`.
- A complete lifecycle can be driven from the UI.
- A simulated failure, relay retry, projection rebuild, and time-travel selection are visibly observable.

### Phase 5 — Polish, seed data, and documentation

**Deliverables:**

- Idempotent seed endpoint/seeder.
- Operational configuration table and exact commands.
- Project `README.md`, architecture/deployment sections, feature decisions, known gaps, and `CHANGELOG.md`.
- Backend Dockerfile and Compose service if not already completed for full-stack local verification.
- Final tests, smoke tests, and clean reset procedure.

**Verification gate:**

```bash
cd event-sourced-payment-service
docker compose down -v
docker compose up --build -d
```

Expected:

- PostgreSQL, backend, and frontend become healthy.
- Flyway runs once against a clean volume.
- Seed data creates every required lifecycle state.
- The documented curl/UI smoke flow succeeds.

## Testing strategy

### Backend tests

Required JUnit 5 tests:

- Aggregate initiation and all valid transitions.
- Every invalid transition and terminal-state command.
- Expired authorization capture.
- Exact monetary ceilings for captures and refunds.
- Positive amount and currency mismatch failures.
- Rehydration at latest and each historical version.
- Duplicate aggregate version returns concurrency exception/`409`.
- Idempotent duplicate initiation.
- Atomic event/outbox rollback.
- Outbox retry schedule, recovery, and terminal `FAILED`.
- Concurrent relay claims do not publish the same row concurrently.
- Duplicate downstream delivery is deduplicated by `event_id`.
- Projector replay order and idempotent updates.
- Projection rebuild reproduces expected read models.
- Database Flyway clean-start migration test.

Prefer sliced unit tests for the aggregate. Use real PostgreSQL or Testcontainers for repository, transaction, relay, and
projection integration tests. Docker-dependent tests must fail with an explicit diagnostic when Docker is unavailable.

### Frontend tests

- Command mutation sends `expectedVersion`.
- Domain `422` and concurrency `409` display distinct messages.
- Event JSON expands and versions are ordered.
- Time-travel selector calls the right endpoint.
- Outbox status filter and live state update.
- Projection rebuild confirmation and refresh.

### Non-functional checks

- Event and read projection queries use documented indexes (`EXPLAIN` for representative payloads when useful).
- No SQL in controllers.
- No command returns a repository persistence type.
- OpenAPI exposes all public endpoints.
- Actuator health distinguishes liveness/readiness and includes database readiness.

## Local deployment architecture

```mermaid
flowchart LR
    Dev["Developer browser"] -->|"localhost:5173"| FE["Vite / frontend container"]
    FE -->|"/api -> localhost:8080"| BE["Spring Boot backend"]
    BE -->|"JDBC / 5432"| PG[("PostgreSQL 16")]
    Relay["Scheduled relay"] --> Sink["In-process simulated sink"]
    BE --- Relay
    Projector["Scheduled projector"] --> PG
    BE --- Projector
```

### Prerequisites

- JDK 21
- Node.js version supported by the chosen Vite version
- Docker and Docker Compose
- Git
- Ports `5432`, `8080`, and `5173` available

### Development without full containers

```bash
cd event-sourced-payment-service
docker compose up -d postgres

cd backend
./gradlew bootRun

# In another terminal
cd event-sourced-payment-service/frontend
npm install
npm run dev
```

Expected local URLs:

- UI: `http://localhost:5173`
- Backend: `http://localhost:8080`
- Health: `http://localhost:8080/actuator/health`
- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- PostgreSQL: `localhost:5432`, database/user/password defined only for local development

### Full local Compose deployment

```bash
cd event-sourced-payment-service
docker compose up --build -d
docker compose ps
```

Compose must provide:

- PostgreSQL health check.
- Named volume for local data.
- Backend dependency on healthy PostgreSQL.
- Backend readiness/health check.
- Frontend dependency on backend health when practical.
- Explicit non-production service names, network names, and volumes.

Reset all local state:

```bash
cd event-sourced-payment-service
docker compose down -v
```

This removes PostgreSQL data and all immutable event history. A `docker compose restart` preserves data. Port
collisions should produce a clear startup failure; Compose must not silently switch the documented ports.

## Production-style deployment plan

The first five phases only require local Compose. The following plan is required as architecture documentation and
establishes the route to a production deployment.

```mermaid
flowchart TB
    Users["Browser clients"] --> HTTPS["HTTPS / CDN / Load balancer"]
    HTTPS --> UI["Static React assets"]
    HTTPS --> API["Payment API replicas"]

    subgraph Compute["Private application runtime"]
        API
        Relay["Relay worker deployment"]
        Projector["Projection worker deployment"]
    end

    subgraph ManagedData["Managed data plane"]
        PG[("Managed PostgreSQL 16<br/>Multi-AZ + backups")]
        Broker["Message broker / downstream sink"]
        Secrets["Secrets manager"]
        Metrics["Metrics, logs, traces"]
    end

    API --> PG
    Relay --> PG
    Relay --> Broker
    Projector --> PG
    API --> Secrets
    API --> Metrics
    Relay --> Metrics
    Projector --> Metrics
```

### Deployment stages

| Stage | Deployment target | Required changes |
|---|---|---|
| Development | Docker Compose | Local credentials, one backend process, simulated sink |
| Test | CI with ephemeral PostgreSQL/Testcontainers | Isolated database, full tests, image build |
| Staging | Container platform + managed PostgreSQL | TLS, managed secrets, broker-backed sink, migrations, telemetry |
| Production | Multi-zone container/service platform | Multi-AZ database, backups/PITR, autoscaling, alarms, controlled rollout |

### Production controls

- Build immutable backend and frontend images; promote the same artifact between environments.
- Run Flyway migrations as a controlled release job or under a single migration leader.
- Do not rebuild existing migrations. Add forward-only migrations.
- Store database credentials and dispatcher credentials in a secret manager.
- Use TLS from client to load balancer and from application to PostgreSQL/broker.
- Separate public frontend ingress from private backend/database networking.
- Deploy health/liveness and readiness endpoints; only readiness controls load-balancer traffic.
- Use PostgreSQL Multi-AZ/high availability, automated backups, and point-in-time recovery.
- Alert on:
  - relay rows older than a threshold,
  - terminal `FAILED` outbox count,
  - projection lag (`max(global_position) - checkpoint`),
  - database connection exhaustion,
  - HTTP 5xx rate,
  - command latency and concurrency conflicts.
- Preserve event retention. Financially relevant immutable events are not automatically deleted without a separate
  archival/compliance design.

### Broker replacement

The simulated dispatcher must be behind an interface. Production implementation options:

| Option | Benefit | Trade-off |
|---|---|---|
| SQS | Managed simple queue, good at-least-once semantics | Ordering/deduplication require explicit design |
| SNS + SQS | Fan-out to independent consumers | More topics/subscriptions and IAM |
| Kafka | Ordered partitions and replayable streams | More operational/configuration complexity |

The selected production sink must accept the domain `event_id` as a deduplication key and preserve event envelope
metadata. Message broker acceptance does not replace PostgreSQL as the source-of-truth event store.

### Worker scaling

- API replicas may execute commands and use PostgreSQL uniqueness constraints for concurrency safety.
- Relay replicas must use safe row claiming (`FOR UPDATE SKIP LOCKED`) to avoid unbounded duplicate concurrent work.
- Projector replicas for the same `projector_name` need checkpoint coordination or a single-worker leadership
  mechanism. Scale only after correctness is verified.
- Rebuild is an administrative operation and must temporarily exclude live projection processing.

### Configuration

| Variable | Example/default | Purpose |
|---|---|---|
| `SERVER_PORT` | `8080` | Backend HTTP port |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://postgres:5432/payments` | PostgreSQL connection |
| `SPRING_DATASOURCE_USERNAME` | local non-production value | Database user |
| `SPRING_DATASOURCE_PASSWORD` | local non-production value | Database password/secret |
| `OUTBOX_RELAY_ENABLED` | `true` | Scheduled relay switch |
| `OUTBOX_BATCH_SIZE` | `20` | Claim size |
| `OUTBOX_MAX_ATTEMPTS` | `5` | Failure threshold |
| `OUTBOX_INITIAL_BACKOFF` | `1s` | First retry delay |
| `PROJECTION_POLL_INTERVAL` | `1s` | Local polling interval |
| `VITE_API_URL` | `/api` or backend URL | Frontend API base |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Local browser origin |

Secrets must not be committed. Local Compose values are for local learning only and must not be reused in staging or
production.

## End-to-end acceptance walkthrough

1. Start PostgreSQL and backend; verify Flyway is successful and health is ready.
2. Initiate `100.00 USD` with idempotency key `demo-001`; verify one event and one pending outbox row.
3. Repeat initiation with the same key and verify the same payment/version and unchanged event count.
4. Enable downstream failure and relay; verify retry count and `last_error` change.
5. Disable failure and relay again; verify the row becomes `PUBLISHED`.
6. Authorize `100.00 USD`.
7. Capture `60.00 USD` and attempt a cumulative capture above `100.00`; the second attempt returns `422`.
8. Refund `20.00 USD`; verify status `PARTIALLY_REFUNDED` and ledger net value `40.00`.
9. Select aggregate version 1 in the UI; verify time-travel state is `INITIATED`.
10. Rebuild projections and verify summary, timeline, checkpoint, and ledger match pre-rebuild values.
11. Submit a stale expected version and verify `409` with no new event/outbox row.

## Documentation deliverables

The final project `README.md` must include:

- Concise architecture summary.
- Decision: problem / alternatives / chosen approach.
- Mermaid architecture and command/outbox flow.
- Repository layout, ports, prerequisites, and configuration table.
- Exact local development commands and working directory.
- Docker Compose startup and reset behavior.
- Phase verification commands and expected outcomes.
- End-to-end acceptance walkthrough.
- Tests and known limitations.
- Production deployment and broker migration notes.
- Data-reset behavior and port-collision behavior.

Each feature package must include a feature `README.md` describing purpose and boundaries. Add all phase additions,
fixes, and user-visible behavior changes to `CHANGELOG.md`.

## Definition of done

The project is complete when:

- All five phase gates pass.
- A clean `docker compose up --build -d` yields a working full stack.
- Event-store rows are immutable and command writes are atomic with outbox writes.
- Stale writes return `409`; invalid domain commands return `422`.
- Relay retries are visible and safe under at-least-once delivery.
- CQRS projections are ordered, idempotent, checkpointed, and fully rebuildable.
- Time-travel rehydration reproduces historical aggregate state.
- The React dashboard supports the required command, inspection, relay, ledger, and rebuild workflows.
- Unit, integration, and frontend tests pass from each module directory.
- Documentation is sufficient for a new developer to start, verify, reset, and deploy the demo without assumptions.
