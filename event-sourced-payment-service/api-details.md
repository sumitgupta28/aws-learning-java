# Event-Sourced Payment Service API Details

## Overview

The service exposes payment lifecycle commands, CQRS read-model queries, settlement ledger data, and administration
operations for the transactional outbox and event projections.

- Base URL: `http://localhost:8080`
- Default database: PostgreSQL database `payments`
- Command source of truth: `event_store`
- Read models: `payment_summary_view`, `payment_audit_timeline`, and `daily_settlement_ledger`
- API responses for errors use RFC 7807 `ProblemDetail` responses with an application `code` and `correlationId`.

```mermaid
flowchart LR
    Client --> Commands["Payment command APIs"]
    Client --> Queries["Projection and event query APIs"]
    Client --> Admin["Outbox and projection admin APIs"]

    Commands -->|"1. load stream"| EventStore[("event_store")]
    Commands -->|"2. append event + outbox"| EventStore
    Commands --> Outbox[("outbox_events")]
    Relay["Scheduled/manual outbox relay"] --> Outbox
    Relay --> Sink["Idempotent simulated downstream"]
    Projector["Scheduled/manual projector"] --> EventStore
    Projector --> Summary[("payment_summary_view")]
    Projector --> Timeline[("payment_audit_timeline")]
    Projector --> Ledger[("daily_settlement_ledger")]
    Queries --> EventStore
    Queries --> Summary
    Queries --> Timeline
    Queries --> Ledger
```

## Database Tables

| Table | Role | Main writes |
|---|---|---|
| `event_store` | Append-only payment event stream | Payment command APIs |
| `payment_idempotency` | Durable idempotency-key-to-payment mapping | Initiate-payment API |
| `outbox_events` | Pending and published integration events | Payment commands and relay APIs |
| `projection_checkpoint` | Last processed global event position | Projection worker and rebuild API |
| `projection_applied_events` | Event deduplication for a projection generation | Projection worker and rebuild API |
| `payment_summary_view` | Current projected payment state | Projection worker |
| `payment_audit_timeline` | Human-readable per-payment event timeline | Projection worker |
| `daily_settlement_ledger` | Daily capture/refund totals by currency | Projection worker |

The `event_store` is protected by a database trigger that rejects `UPDATE` and `DELETE`. The unique
`(aggregate_id, aggregate_version)` constraint provides optimistic concurrency. The command-side transaction
typically writes the event and its outbox row together, so those records commit or roll back as one unit.

## API Inventory

| API name | Method and path | High-level purpose |
|---|---|---|
| Initiate payment | `POST /api/payments` | Create a payment or return the result for an existing idempotency key |
| Authorize or decline payment | `POST /api/payments/{paymentId}/authorize` | Approve a payment or record an authorization failure |
| Capture payment | `POST /api/payments/{paymentId}/capture` | Capture all or part of authorized funds |
| Refund payment | `POST /api/payments/{paymentId}/refund` | Refund all or part of captured funds |
| Cancel payment | `POST /api/payments/{paymentId}/cancel` | Cancel an initiated or uncaptured authorized payment |
| List payments | `GET /api/payments` | Read all projected payment summaries |
| Get payment | `GET /api/payments/{paymentId}` | Read one projected payment summary |
| Inspect payment events | `GET /api/payments/{paymentId}/events` | Read the immutable event envelopes |
| Get payment timeline | `GET /api/payments/{paymentId}/timeline` | Read the projected audit timeline |
| Rehydrate payment | `GET /api/payments/{paymentId}/rehydrate?toVersion={version}` | Rebuild aggregate state to a historical version |
| List daily settlement ledger | `GET /api/ledger/daily` | Read daily captured, refunded, and net amounts |
| Inspect outbox | `GET /api/admin/outbox?status={status}` | Read outbox delivery state |
| Run outbox relay | `POST /api/admin/outbox/relay-now` | Process one batch of due outbox rows |
| Simulate outbox failure | `POST /api/admin/outbox/simulate-failure` | Configure in-memory downstream failures |
| Rebuild projections | `POST /api/admin/projections/rebuild` | Recreate all read models from the event log |
| Get projection checkpoint | `GET /api/admin/projections/checkpoint` | Report projection progress and lag |
| Seed sample data | `POST /api/admin/seed` | Create deterministic lifecycle examples |

---

## Payment Command APIs

### API Name: Initiate Payment

**Endpoint**

`POST /api/payments`

**High level**

Creates a `PaymentIntent` by durably claiming an idempotency key, appending a `PaymentInitiated` event at aggregate
version 1, and inserting a matching `PENDING` outbox row. Reusing the same idempotency key returns the existing
payment if `orderId`, `amount`, and `currency` match.

**Detailed step-by-step flow with database operations**

1. The API validates `orderId`, `amount`, `currency`, and `idempotencyKey`. `amount` must be positive and fit
   `NUMERIC(19,2)`.
2. The command service starts a transaction and generates a candidate payment UUID.
3. It attempts to claim the key:
   ```sql
   INSERT INTO payment_idempotency (idempotency_key, payment_id, created_at)
   VALUES (?, ?, ?)
   ON CONFLICT (idempotency_key) DO NOTHING;
   ```
4. If the key was already claimed:
   1. The service looks up the existing payment:
      ```sql
      SELECT payment_id
      FROM payment_idempotency
      WHERE idempotency_key = ?;
      ```
   2. It loads the immutable stream:
      ```sql
      SELECT event_type, event_data
      FROM event_store
      WHERE aggregate_type = 'PaymentIntent'
        AND aggregate_id = ?
      ORDER BY aggregate_version;
      ```
   3. It compares the first `PaymentInitiated` event with the incoming `orderId`, `amount`, and `currency`.
   4. A mismatch returns `409 IDEMPOTENCY_CONFLICT`; otherwise it rehydrates the current aggregate and returns
      `200 OK` without adding a new event.
5. For a new key, the service creates and validates a `PaymentInitiated` event.
6. It serializes the event and writes the command source of truth:
   ```sql
   INSERT INTO event_store (
       event_id, aggregate_type, aggregate_id, aggregate_version,
       event_type, event_data, metadata, occurred_at
   )
   VALUES (?, 'PaymentIntent', ?, 1, 'PaymentInitiated', ?::JSONB, ?::JSONB, ?);
   ```
7. In the same transaction, it inserts the transactional outbox record:
   ```sql
   INSERT INTO outbox_events (
       outbox_id, event_id, aggregate_id, event_type, payload,
       status, retry_count, next_attempt_at, created_at
   )
   VALUES (?, ?, ?, 'PaymentInitiated', ?::JSONB, 'PENDING', 0, ?, ?);
   ```
8. The transaction commits all three related records: idempotency mapping, event, and outbox row. If any insert
   fails, the transaction rolls back.
9. The API returns `201 Created` with a `Location` header pointing to `/api/payments/{paymentId}`.

### API Name: Authorize or Decline Payment

**Endpoint**

`POST /api/payments/{paymentId}/authorize`

**High level**

Loads and rehydrates a payment, checks `expectedVersion`, and appends either `PaymentAuthorized` or
`PaymentAuthorizationFailed`.

**Detailed step-by-step flow with database operations**

1. The API validates `expectedVersion` as at least 1 and validates the supplied currency.
2. The service loads the aggregate stream:
   ```sql
   SELECT event_type, event_data
   FROM event_store
   WHERE aggregate_type = 'PaymentIntent'
     AND aggregate_id = ?
   ORDER BY aggregate_version;
   ```
   An empty stream returns `404 PAYMENT_NOT_FOUND`.
3. The service replays the events in order and checks that the rehydrated version equals `expectedVersion`.
   A stale version returns `409 OPTIMISTIC_CONCURRENCY`.
4. For a successful authorization, the domain validates that:
   - the current status is `INITIATED`;
   - currency matches;
   - amount is positive;
   - authorization reference is present;
   - expiry is after the event timestamp.
5. For `simulateDecline: true`, the domain instead validates the decline code and reason and records
   `PaymentAuthorizationFailed`. Both decline and authorization amounts are not mandatory at Jakarta-validation
   level, but the relevant domain path must receive the fields it requires.
6. The service atomically inserts the new event at `expectedVersion + 1` and a corresponding outbox row. The
   unique constraint on `(aggregate_id, aggregate_version)` converts a concurrent insert into
   `409 OPTIMISTIC_CONCURRENCY`.
7. The event and outbox inserts use the same SQL shapes as initiation with the appropriate event type and payload.
8. The service rehydrates the updated local stream and returns `200 OK` with the resulting payment state.

### API Name: Capture Payment

**Endpoint**

`POST /api/payments/{paymentId}/capture`

**High level**

Adds a `PaymentCaptured` event for a full or partial capture of authorized funds.

**Detailed step-by-step flow with database operations**

1. The service loads the complete payment stream in aggregate-version order and verifies that it exists and that
   its current version equals `expectedVersion`.
2. It rehydrates the payment and validates that:
   - the current state is `AUTHORIZED`;
   - currency matches;
   - the amount is positive;
   - `captureRef` is present;
   - the authorization has not expired;
   - cumulative captured amount will not exceed the authorized amount.
3. It inserts one `PaymentCaptured` event at `expectedVersion + 1` into `event_store`.
4. It inserts one `PENDING` `PaymentCaptured` row into `outbox_events` in the same transaction.
5. A projection later updates `payment_summary_view`:
   ```sql
   UPDATE payment_summary_view
   SET captured_amount = captured_amount + ?,
       status = CASE
           WHEN captured_amount + ? = authorized_amount THEN 'CAPTURED'
           ELSE 'AUTHORIZED'
       END,
       current_version = ?,
       updated_at = ?
   WHERE payment_id = ?;
   ```
6. The projection also selects the currency and upserts that UTC date/currency's `daily_settlement_ledger`
   capture totals.
7. The API immediately returns the command-side aggregate rebuilt from the event stream; projected query APIs may
   lag until the projector advances its checkpoint.

### API Name: Refund Payment

**Endpoint**

`POST /api/payments/{paymentId}/refund`

**High level**

Adds a `PaymentRefunded` event for a full or partial refund of captured funds.

**Detailed step-by-step flow with database operations**

1. The service reads and rehydrates the payment event stream and checks `expectedVersion`.
2. It validates that the state is `CAPTURED` or `PARTIALLY_REFUNDED`, the currency matches, the refund amount is
   positive, the reference and reason are present, and cumulative refunds will not exceed captured funds.
3. It inserts a `PaymentRefunded` event at the next aggregate version and inserts its transactional outbox row in
   the same transaction.
4. During projection, `payment_summary_view.refunded_amount` is increased and status becomes `REFUNDED` when all
   captured funds are refunded, otherwise `PARTIALLY_REFUNDED`.
5. The projector upserts the daily ledger with the refund amount:
   ```sql
   INSERT INTO daily_settlement_ledger (
       settlement_date, currency, gross_captured,
       total_refunded, net_settled
   )
   VALUES (?, ?, 0, ?, -?)
   ON CONFLICT (settlement_date, currency) DO UPDATE
   SET total_refunded = daily_settlement_ledger.total_refunded + EXCLUDED.total_refunded,
       net_settled = daily_settlement_ledger.net_settled - EXCLUDED.total_refunded;
   ```
6. The API returns `200 OK` with the newly rehydrated aggregate.

### API Name: Cancel Payment

**Endpoint**

`POST /api/payments/{paymentId}/cancel`

**High level**

Appends a `PaymentCancelled` event for a payment that is still `INITIATED` or `AUTHORIZED` and has not started
capture.

**Detailed step-by-step flow with database operations**

1. The service loads the event stream, verifies the payment exists, and checks `expectedVersion`.
2. It folds the stream into `PaymentIntent`.
3. The domain allows cancellation only from `INITIATED` or `AUTHORIZED`, and rejects cancellation after any capture.
4. It inserts `PaymentCancelled` at the next aggregate version into `event_store`.
5. It inserts one `PaymentCancelled` outbox row into `outbox_events` in the same transaction.
6. The projector later updates the summary status:
   ```sql
   UPDATE payment_summary_view
   SET status = 'CANCELLED',
       current_version = ?,
       updated_at = ?
   WHERE payment_id = ?;
   ```
7. The API returns `200 OK` with the resulting aggregate state.

---

## Payment and Ledger Query APIs

### API Name: List Payments

**Endpoint**

`GET /api/payments`

**High level**

Lists the eventually consistent CQRS payment summaries newest first.

**Detailed step-by-step flow with database operations**

1. The query service calls the projection repository; it does not read `event_store`.
2. The database query is:
   ```sql
   SELECT payment_id, order_id, status, currency,
          authorized_amount, captured_amount, refunded_amount,
          current_version, updated_at
   FROM payment_summary_view
   ORDER BY updated_at DESC, payment_id;
   ```
3. Rows are mapped to `PaymentSummaryResponse` records and returned as a JSON array.
4. A command accepted just before this request may not appear yet if the projection checkpoint is behind the
   latest event-store position.

### API Name: Get Payment

**Endpoint**

`GET /api/payments/{paymentId}`

**High level**

Gets one payment from the projected summary table.

**Detailed step-by-step flow with database operations**

1. The service executes:
   ```sql
   SELECT payment_id, order_id, status, currency,
          authorized_amount, captured_amount, refunded_amount,
          current_version, updated_at
   FROM payment_summary_view
   WHERE payment_id = ?;
   ```
2. If the payment has no projected row, the API returns `404 PAYMENT_NOT_FOUND`.
3. Otherwise, the projected row is returned as `PaymentSummaryResponse`.

### API Name: Inspect Payment Events

**Endpoint**

`GET /api/payments/{paymentId}/events`

**High level**

Returns the immutable event-store envelopes for one payment, ordered by aggregate version.

**Detailed step-by-step flow with database operations**

1. The query executes:
   ```sql
   SELECT global_position, aggregate_version, event_type, event_data
   FROM event_store
   WHERE aggregate_type = 'PaymentIntent'
     AND aggregate_id = ?
   ORDER BY aggregate_version;
   ```
2. Each JSON payload is deserialized into its typed event record.
3. The response includes `globalPosition`, `aggregateVersion`, `eventId`, `eventType`, `occurredAt`, and the event
   payload.
4. If no rows are found, the API returns `404 PAYMENT_NOT_FOUND`.

### API Name: Get Payment Timeline

**Endpoint**

`GET /api/payments/{paymentId}/timeline`

**High level**

Returns the human-readable audit timeline built by the CQRS projector.

**Detailed step-by-step flow with database operations**

1. Before querying the projection, the service verifies that the aggregate exists in `event_store`:
   ```sql
   SELECT event_type, event_data
   FROM event_store
   WHERE aggregate_type = 'PaymentIntent'
     AND aggregate_id = ?
   ORDER BY aggregate_version;
   ```
2. It then reads the projected timeline:
   ```sql
   SELECT event_id, payment_id, sequence_no, event_type,
          summary, actor_or_ref, occurred_at
   FROM payment_audit_timeline
   WHERE payment_id = ?
   ORDER BY sequence_no;
   ```
3. The rows are mapped to `PaymentTimelineResponse`.
4. An existing payment may temporarily return an incomplete timeline while its projections lag.

### API Name: Rehydrate Payment

**Endpoint**

`GET /api/payments/{paymentId}/rehydrate?toVersion={version}`

**High level**

Reconstructs `PaymentIntent` by replaying its immutable event prefix. Without `toVersion`, it returns the latest
state.

**Detailed step-by-step flow with database operations**

1. The service loads the current event stream to determine whether the aggregate exists and what its current
   version is.
2. `toVersion` defaults to the number of events in the current stream.
3. A requested version below 1 or above the current version returns
   `422 INVALID_AGGREGATE_VERSION`.
4. The requested event prefix is read:
   ```sql
   SELECT event_type, event_data
   FROM event_store
   WHERE aggregate_type = 'PaymentIntent'
     AND aggregate_id = ?
     AND aggregate_version <= ?
   ORDER BY aggregate_version;
   ```
5. The service folds the prefix into `PaymentIntent` and returns:
   - requested version;
   - current version;
   - reconstructed payment state;
   - applied event type names.

### API Name: List Daily Settlement Ledger

**Endpoint**

`GET /api/ledger/daily`

**High level**

Lists projected daily capture, refund, and net settlement totals, grouped by UTC date and currency.

**Detailed step-by-step flow with database operations**

1. The service reads the projection:
   ```sql
   SELECT settlement_date, currency, gross_captured,
          total_refunded, net_settled
   FROM daily_settlement_ledger
   ORDER BY settlement_date DESC, currency;
   ```
2. Each row is mapped to `DailyLedgerResponse`.
3. The ledger is not updated during command execution. It changes only when the asynchronous projector applies a
   `PaymentCaptured` or `PaymentRefunded` event.

---

## Outbox and Administration APIs

### API Name: Inspect Outbox

**Endpoint**

`GET /api/admin/outbox`

Optional query parameter: `status=PENDING|PUBLISHED|FAILED`.

**High level**

Shows outbox delivery state, retry count, next attempt time, publication time, and the last error.

**Detailed step-by-step flow with database operations**

1. Without `status`, the controller executes:
   ```sql
   SELECT outbox_id, event_id, aggregate_id, event_type, payload::TEXT,
          status, retry_count, next_attempt_at, published_at,
          last_error, created_at
   FROM outbox_events
   ORDER BY created_at DESC;
   ```
2. With `status`, the same query includes `WHERE status = ?`.
3. The API maps rows to `OutboxEventResponse`. The stored JSON payload is intentionally not included in this
   response model.

### API Name: Run Outbox Relay

**Endpoint**

`POST /api/admin/outbox/relay-now`

**High level**

Immediately runs one transactional outbox batch. The scheduled relay performs the same operation at the
configured polling interval.

**Detailed step-by-step flow with database operations**

1. The relay starts a transaction and captures the current time.
2. It locks due pending rows without blocking another relay worker:
   ```sql
   SELECT outbox_id, event_id, aggregate_id, event_type, payload::TEXT,
          status, retry_count, next_attempt_at, published_at,
          last_error, created_at
   FROM outbox_events
   WHERE status = 'PENDING'
     AND next_attempt_at <= ?
   ORDER BY created_at, outbox_id
   FOR UPDATE SKIP LOCKED
   LIMIT ?;
   ```
   The default batch limit is 20.
3. For each row, the simulated dispatcher publishes using `eventId` as its idempotency key. Duplicate delivery of
   the same event ID is ignored by the in-memory sink.
4. A successful delivery marks the row published:
   ```sql
   UPDATE outbox_events
   SET status = 'PUBLISHED',
       published_at = ?,
       last_error = NULL
   WHERE outbox_id = ?;
   ```
5. A delivery failure increments `retry_count` and computes exponential backoff. The row remains `PENDING` until
   the configured maximum attempts, then becomes `FAILED`:
   ```sql
   UPDATE outbox_events
   SET retry_count = ?,
       next_attempt_at = ?,
       status = ?,
       last_error = ?
   WHERE outbox_id = ?;
   ```
6. The API returns an `OperationCountResponse` containing operation `outbox-relay` and the number of claimed rows.

### API Name: Simulate Outbox Failure

**Endpoint**

`POST /api/admin/outbox/simulate-failure`

**Request example**

```json
{
  "enabled": true,
  "failureCount": 2
}
```

**High level**

Enables or disables failures in the in-memory downstream dispatcher. `failureCount: -1` keeps failing until the
simulation is disabled.

**Detailed step-by-step flow with database operations**

1. The controller converts a missing failure count to `-1`.
2. It updates in-memory `AtomicBoolean` and `AtomicInteger` state in the simulated dispatcher.
3. No database operation occurs.
4. On the next relay attempt, the dispatcher throws a simulated failure while the configured failure budget
   remains.
5. The relay records the failure in `outbox_events` and applies its normal retry policy.
6. The API returns the resulting `enabled` and `failureCount` values.

### API Name: Rebuild Projections

**Endpoint**

`POST /api/admin/projections/rebuild`

**High level**

Clears every payment read model and replays the append-only event store from global position zero.

**Detailed step-by-step flow with database operations**

1. The rebuild acquires the row lock on `projection_checkpoint`:
   ```sql
   SELECT projector_name, last_global_position, updated_at
   FROM projection_checkpoint
   WHERE projector_name = 'payment-projector'
   FOR UPDATE;
   ```
   This prevents normal projection polling and rebuild work from advancing the checkpoint concurrently.
2. It truncates all rebuildable projection data:
   ```sql
   TRUNCATE TABLE
       payment_summary_view,
       payment_audit_timeline,
       daily_settlement_ledger,
       projection_applied_events;
   ```
3. It resets the checkpoint to zero:
   ```sql
   UPDATE projection_checkpoint
   SET last_global_position = 0,
       updated_at = ?
   WHERE projector_name = 'payment-projector';
   ```
4. It repeatedly reads batches ordered globally:
   ```sql
   SELECT global_position, aggregate_version, event_type, event_data
   FROM event_store
   WHERE global_position > ?
   ORDER BY global_position
   LIMIT ?;
   ```
5. For each event, it claims projection-side idempotency:
   ```sql
   INSERT INTO projection_applied_events (event_id, global_position)
   VALUES (?, ?)
   ON CONFLICT (event_id) DO NOTHING;
   ```
6. A newly claimed event updates `payment_summary_view`, inserts its `payment_audit_timeline` row, and updates
   `daily_settlement_ledger` when the event is a capture or refund.
7. After each complete batch, the checkpoint advances:
   ```sql
   UPDATE projection_checkpoint
   SET last_global_position = ?,
       updated_at = ?
   WHERE projector_name = 'payment-projector';
   ```
8. The API returns `projection-rebuild` and the number of event positions processed.

### API Name: Get Projection Checkpoint

**Endpoint**

`GET /api/admin/projections/checkpoint`

**High level**

Reports the last projected global position, the latest event-store position, and the difference as lag.

**Detailed step-by-step flow with database operations**

1. The checkpoint is read without a lock:
   ```sql
   SELECT projector_name, last_global_position, updated_at
   FROM projection_checkpoint
   WHERE projector_name = 'payment-projector';
   ```
2. The latest event-store position is read:
   ```sql
   SELECT COALESCE(MAX(global_position), 0)
   FROM event_store;
   ```
3. Lag is calculated as
   `max(0, latestGlobalPosition - lastGlobalPosition)`.
4. The values are returned as `ProjectionCheckpointResponse`.

### API Name: Seed Sample Data

**Endpoint**

`POST /api/admin/seed`

**High level**

Creates deterministic examples for initiated, authorized, captured, partially refunded, cancelled, and declined
payment states. Existing deterministic idempotency keys are not duplicated.

**Detailed step-by-step flow with database operations**

1. The controller starts a sample-data transaction and calls the normal payment command service.
2. For each deterministic key (`sample-initiated`, `sample-authorized`, and so on), it runs the initiation
   idempotency claim described in the Initiate Payment API.
3. If a key already exists, the stream is loaded and the sample's state is compared by the normal idempotent
   initiation flow; that sample is not counted as newly created.
4. New samples proceed through normal lifecycle commands:
   - initiated: one `PaymentInitiated`;
   - authorized: initiation plus `PaymentAuthorized`;
   - captured: initiation, authorization, and `PaymentCaptured`;
   - partially refunded: initiation, authorization, capture, and `PaymentRefunded`;
   - cancelled: initiation and `PaymentCancelled`;
   - declined: initiation and `PaymentAuthorizationFailed`.
5. Every event insertion and corresponding outbox insertion occurs through the same event/outbox persistence
   transaction path used by public commands.
6. Projection and outbox delivery do not happen synchronously as part of the seed endpoint; the scheduled workers,
   or their manual admin endpoints, process the newly committed rows.
7. The API returns `sample-data` and the number of newly created payment aggregates.

## Scheduled Background Flows

The outbox and projection scheduled methods do not add separate HTTP APIs but affect the observable state of the
APIs above.

### Scheduled Outbox Relay

At the default one-second interval, the relay:

1. claims due `PENDING` rows with `FOR UPDATE SKIP LOCKED`;
2. publishes each event to the idempotent in-memory sink;
3. marks it `PUBLISHED`, or updates retry state and `next_attempt_at`;
4. eventually marks the row `FAILED` after the configured maximum attempts.

### Scheduled CQRS Projection

At the default one-second interval, the projector:

1. locks the `payment-projector` checkpoint;
2. reads the next event batch after `last_global_position`;
3. claims each event in `projection_applied_events`;
4. applies it to payment summary, audit timeline, and, when applicable, daily ledger;
5. advances the checkpoint only after the batch's database changes.

This checkpointing plus event-claim insert makes projection processing restartable and prevents duplicate
projection side effects within a rebuild generation.
