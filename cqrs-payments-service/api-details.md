# CQRS Payment Service API Details

## API Architecture

The service separates HTTP commands from reads:

- Commands are accepted at `/api/v1/commands/payments/**`.
- Projected reads are served at `/api/v1/queries/payments/**`.
- A successful command returns `202 Accepted` because outbox projection is asynchronous.
- Command responses include a `Location` header pointing to the query endpoint.

```mermaid
flowchart LR
    Client -->|"1. command"| CommandAPI["Command endpoint"]
    CommandAPI -->|"2. transaction"| WriteDB[("write_model.payments<br/>+ outbox_events")]
    CommandAPI -->|"3. 202 + Location"| Client
    WriteDB -->|"4. FOR UPDATE SKIP LOCKED"| Relay["Outbox relay"]
    Relay -->|"5. version-guarded projection"| ReadDB[("read_model.payment_summary_view")]
    Client -->|"6. poll/read Location"| QueryAPI["Query endpoint"]
    QueryAPI --> ReadDB
```

## Common HTTP Conventions

### Content type

- Requests and responses use `application/json`.
- Timestamps use ISO-8601 UTC values.
- Identifiers in URLs and JSON are UUIDs.
- All money is a `long` represented in minor currency units.

### Successful command response

```json
{
  "paymentId": "6be67282-0872-493a-b0dd-1f5cc2e1ab88",
  "version": 2,
  "status": "CAPTURED",
  "acceptedAt": "2026-12-23T16:20:00Z"
}
```

Successful command headers:

```http
HTTP/1.1 202 Accepted
Location: /api/v1/queries/payments/6be67282-0872-493a-b0dd-1f5cc2e1ab88
```

### RFC 7807 error response

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "The expected payment version is stale.",
  "instance": "/api/v1/commands/payments/{id}/capture",
  "code": "OPTIMISTIC_CONCURRENCY_CONFLICT",
  "correlationId": "e3bcdd8a-bfa3-4c50-9bb6-e2eb13f5f6d1",
  "paymentId": "6be67282-0872-493a-b0dd-1f5cc2e1ab88"
}
```

## API Inventory

| API name | Method and path | High-level behavior |
|---|---|---|
| Authorize payment | `POST /api/v1/commands/payments/authorize` | Create an `AUTHORIZED` payment, idempotently |
| Capture payment | `POST /api/v1/commands/payments/{id}/capture` | Move `AUTHORIZED` payment to `CAPTURED` |
| Refund payment | `POST /api/v1/commands/payments/{id}/refund` | Add a partial or full refund |
| Cancel payment | `POST /api/v1/commands/payments/{id}/cancel` | Move an uncaptured `AUTHORIZED` payment to `CANCELLED` |
| Get payment | `GET /api/v1/queries/payments/{id}` | Read one projected payment |
| List merchant payments | `GET /api/v1/queries/payments?merchantId=...` | Read a keyset-paginated merchant list |

## Shared Command Database Flow

All commands are transactional and follow the same consistency boundary.

1. Load the relevant payment from `write_model.payments`.
2. Convert the persistence record into the `Payment` domain model.
3. Validate `expectedVersion` and the domain transition.
4. Produce a full post-command event snapshot.
5. Update the payment with optimistic concurrency:
   ```sql
   UPDATE write_model.payments
   SET captured_cents = ?,
       refunded_cents = ?,
       status = ?,
       version = version + 1,
       updated_at = ?
   WHERE id = ?
     AND version = ?;
   ```
6. Require exactly one updated row. Zero rows are translated to:
   - `404 PAYMENT_NOT_FOUND` if the payment does not exist; otherwise
   - `409 OPTIMISTIC_CONCURRENCY_CONFLICT`.
7. Insert one event into the outbox:
   ```sql
   INSERT INTO write_model.outbox_events (
       id,
       aggregate_type,
       aggregate_id,
       event_type,
       aggregate_version,
       payload,
       status,
       retry_count,
       next_attempt_at,
       created_at
   )
   VALUES (?, 'Payment', ?, ?, ?, ?::JSONB, 'PENDING', 0, ?, ?);
   ```
8. Commit the payment and outbox row atomically. Any failure rolls back both.
9. Return `202 Accepted` with the accepted payment version and query `Location`.

The relay, not the command request, updates the projection.

---

## API Name: Authorize Payment

### Request

`POST /api/v1/commands/payments/authorize`

```json
{
  "merchantId": "merchant-42",
  "orderId": "order-1001",
  "amountCents": 12500,
  "currency": "USD",
  "idempotencyKey": "merchant-42:order-1001"
}
```

### High-level purpose

Creates an `AUTHORIZED` payment. This is the only creation command. Reusing an idempotency key with identical
immutable fields returns the existing payment version without charging, updating, or appending another outbox
event.

### Detailed step-by-step flow

1. Jakarta Validation rejects blank merchant/order/key/currency and `amountCents <= 0` with `400`.
2. The service queries by the durable idempotency key:
   ```sql
   SELECT id, merchant_id, order_id, idempotency_key,
          amount_cents, captured_cents, refunded_cents,
          currency, status, version, created_at, updated_at
   FROM write_model.payments
   WHERE idempotency_key = ?;
   ```
3. If a row exists:
   - Compare `merchantId`, `orderId`, `amountCents`, and `currency`.
   - Return the existing payment as a `202 Accepted` idempotent replay if all fields match.
   - Return `409 IDEMPOTENCY_CONFLICT` if any immutable field differs.
   - Do not update the payment and do not enqueue an event.
4. If no row exists, generate a UUID and create a `Payment` domain object in `AUTHORIZED` state at version 1.
5. Within one transaction, insert the payment:
   ```sql
   INSERT INTO write_model.payments (
       id, merchant_id, order_id, idempotency_key,
       amount_cents, captured_cents, refunded_cents,
       currency, status, version, created_at, updated_at
   )
   VALUES (?, ?, ?, ?, ?, 0, 0, ?, 'AUTHORIZED', 1, ?, ?);
   ```
6. Insert a `PaymentAuthorized` outbox event with:
   - `aggregate_id = payment.id`;
   - `aggregate_version = 1`;
   - the complete post-command payment state as JSONB.
7. If a concurrent request wins the unique `idempotency_key`, reload that row and run the same payload comparison.
   The loser still must not insert an outbox event.
8. Return `202 Accepted`, version 1, and the query `Location`.

### Expected responses

- `202 Accepted`: new authorization or matching idempotent retry.
- `400 Bad Request`: validation failure.
- `409 Conflict`: key reused with a different payload.
- `500 Internal Server Error`: persistence failure.

### Related scenario request payloads

Matching idempotent retry (returns the existing payment without a new event):

```json
{
  "merchantId": "merchant-42",
  "orderId": "order-1001",
  "amountCents": 12500,
  "currency": "USD",
  "idempotencyKey": "merchant-42:order-1001"
}
```

Idempotency conflict (the same key is reused for a different amount):

```json
{
  "merchantId": "merchant-42",
  "orderId": "order-1001",
  "amountCents": 15000,
  "currency": "USD",
  "idempotencyKey": "merchant-42:order-1001"
}
```

Invalid request:

```json
{
  "merchantId": "",
  "orderId": "order-1001",
  "amountCents": 0,
  "currency": "US",
  "idempotencyKey": ""
}
```

---

## API Name: Capture Payment

### Request

`POST /api/v1/commands/payments/{paymentId}/capture`

```json
{
  "expectedVersion": 1
}
```

### High-level purpose

Captures the full authorized amount and moves the payment from `AUTHORIZED` to `CAPTURED`.

### Detailed step-by-step flow

1. Validate a positive `expectedVersion`.
2. Load the payment by ID:
   ```sql
   SELECT id, merchant_id, order_id, idempotency_key,
          amount_cents, captured_cents, refunded_cents,
          currency, status, version, created_at, updated_at
   FROM write_model.payments
   WHERE id = ?;
   ```
3. Return `404 PAYMENT_NOT_FOUND` when no row exists.
4. Reconstruct `Payment` and require `version == expectedVersion`.
5. The domain permits capture only from `AUTHORIZED`; it sets:
   - `capturedCents = amountCents`;
   - `status = CAPTURED`;
   - `refundedCents = 0`.
6. The repository updates the row only if the expected version is unchanged:
   ```sql
   UPDATE write_model.payments
   SET captured_cents = ?,
       status = 'CAPTURED',
       version = version + 1,
       updated_at = ?
   WHERE id = ?
     AND version = ?;
   ```
7. Insert a `PaymentCaptured` outbox row with the updated version and complete snapshot in the same transaction.
8. Return `202 Accepted`, normally version 2, and the query URL.

### Expected errors

- `404`: unknown payment.
- `409`: stale `expectedVersion`.
- `422 PAYMENT_DOMAIN_VIOLATION`: payment is not `AUTHORIZED`.

### Related scenario request payloads

Valid capture request:

```json
{
  "expectedVersion": 1
}
```

Stale-version replay after the payment is already at version 2:

```json
{
  "expectedVersion": 1
}
```

Invalid transition request for a cancelled or already captured payment:

```json
{
  "expectedVersion": 2
}
```

The request shape is the same for these capture scenarios. `expectedVersion` and the persisted payment state determine
whether the request succeeds, conflicts, or violates a domain transition.

---

## API Name: Refund Payment

### Request

`POST /api/v1/commands/payments/{paymentId}/refund`

```json
{
  "expectedVersion": 2,
  "refundedCents": 2500
}
```

`refundedCents` is the amount of this refund operation, not the cumulative refund.

### High-level purpose

Adds a partial or final refund after capture. The service updates the cumulative `refunded_cents` and derives
`PARTIALLY_REFUNDED` or `REFUNDED`.

### Detailed step-by-step flow

1. Validate `expectedVersion > 0` and `refundedCents > 0`.
2. Load the payment by ID and verify `expectedVersion`.
3. The domain allows refunds only from `CAPTURED` or `PARTIALLY_REFUNDED`.
4. Use checked arithmetic to calculate:
   `newRefundedCents = currentRefundedCents + requestedRefundedCents`.
5. Reject when the new cumulative refund exceeds `capturedCents`.
6. Derive status:
   - `REFUNDED` when `newRefundedCents == capturedCents`;
   - otherwise `PARTIALLY_REFUNDED`.
7. Optimistically update `refunded_cents`, `status`, `version`, and `updated_at`.
8. Insert either `PaymentPartiallyRefunded` or `PaymentRefunded` into `write_model.outbox_events`.
9. Commit the update and event together and return `202 Accepted`.

### Expected errors

- `404`: unknown payment.
- `409`: stale version.
- `422`: invalid refund amount, invalid state, or refund exceeding captured funds.

### Related scenario request payloads

Partial refund:

```json
{
  "expectedVersion": 2,
  "refundedCents": 2500
}
```

Final refund after a prior refund of 2,500 cents:

```json
{
  "expectedVersion": 3,
  "refundedCents": 10000
}
```

Refund exceeding the captured amount:

```json
{
  "expectedVersion": 2,
  "refundedCents": 12501
}
```

Stale refund request:

```json
{
  "expectedVersion": 1,
  "refundedCents": 1000
}
```

---

## API Name: Cancel Payment

### Request

`POST /api/v1/commands/payments/{paymentId}/cancel`

```json
{
  "expectedVersion": 1
}
```

### High-level purpose

Cancels an authorized payment that has no captured funds.

### Detailed step-by-step flow

1. Load the payment by ID and verify `expectedVersion`.
2. The domain validates that the current status is exactly `AUTHORIZED`.
3. It rejects cancellation for `CAPTURED`, `PARTIALLY_REFUNDED`, `REFUNDED`, or `CANCELLED`.
4. Update the row:
   ```sql
   UPDATE write_model.payments
   SET status = 'CANCELLED',
       version = version + 1,
       updated_at = ?
   WHERE id = ?
     AND version = ?;
   ```
5. Insert a `PaymentCancelled` outbox event containing the complete `CANCELLED` snapshot.
6. Commit both writes and return `202 Accepted`.

### Expected errors

- `404`: unknown payment.
- `409`: stale version.
- `422`: cancellation is not valid in the current state.

### Related scenario request payloads

Valid cancellation of an `AUTHORIZED` payment at version 1:

```json
{
  "expectedVersion": 1
}
```

Invalid cancellation after a capture at version 2:

```json
{
  "expectedVersion": 2
}
```

Stale cancellation of a payment that has advanced beyond version 1:

```json
{
  "expectedVersion": 1
}
```

---

## API Name: Get Projected Payment

### Request

`GET /api/v1/queries/payments/{paymentId}`

Concrete request:

```http
GET /api/v1/queries/payments/6be67282-0872-493a-b0dd-1f5cc2e1ab88 HTTP/1.1
Host: localhost:8080
Accept: application/json
```

The request has no JSON body.

### High-level purpose

Returns the current read-model payment. It reads only `read_model.payment_summary_view`.

### Response

```json
{
  "paymentId": "6be67282-0872-493a-b0dd-1f5cc2e1ab88",
  "merchantId": "merchant-42",
  "orderId": "order-1001",
  "amountCents": 12500,
  "capturedCents": 12500,
  "refundedCents": 2500,
  "netSettledCents": 10000,
  "currency": "USD",
  "status": "PARTIALLY_REFUNDED",
  "lastEventType": "PaymentPartiallyRefunded",
  "lastVersion": 3,
  "createdAt": "2026-12-23T16:00:00Z",
  "updatedAt": "2026-12-23T16:10:00Z",
  "projectedAt": "2026-12-23T16:10:01Z"
}
```

### Detailed step-by-step flow

1. The query service starts a read-only transaction.
2. It executes:
   ```sql
   SELECT payment_id, merchant_id, order_id, amount_cents,
          captured_cents, refunded_cents, net_settled_cents,
          currency, status, last_event_type, last_version,
          created_at, updated_at, projected_at
   FROM read_model.payment_summary_view
   WHERE payment_id = ?;
   ```
3. No `write_model` table is queried.
4. Missing projection returns `404 PAYMENT_NOT_FOUND`, which can be transient immediately after `202`.
5. The response version is `lastVersion`, so clients can poll until an expected command version is visible.

---

## API Name: List Merchant Payments

### Request

`GET /api/v1/queries/payments?merchantId=merchant-42&limit=20`

Next page:

`GET /api/v1/queries/payments?merchantId=merchant-42&limit=20&cursor=ey...`

Concrete first-page request:

```http
GET /api/v1/queries/payments?merchantId=merchant-42&limit=20 HTTP/1.1
Host: localhost:8080
Accept: application/json
```

Concrete next-page request:

```http
GET /api/v1/queries/payments?merchantId=merchant-42&limit=20&cursor=eyJ2IjoxLCJtIjoiem... HTTP/1.1
Host: localhost:8080
Accept: application/json
```

The request has no JSON body. The query payload is carried in URL parameters:

| Parameter | Required | Example | Meaning |
|---|---:|---|---|
| `merchantId` | Yes | `merchant-42` | Merchant whose projected payments are listed |
| `limit` | No | `20` | Page size from 1 through 100 |
| `cursor` | No | `eyJ2IjoxLCJtIjoiem...` | Opaque keyset position from the previous page |

Invalid page-size request:

```http
GET /api/v1/queries/payments?merchantId=merchant-42&limit=101 HTTP/1.1
Host: localhost:8080
Accept: application/json
```

Merchant/cursor mismatch request:

```http
GET /api/v1/queries/payments?merchantId=merchant-99&limit=20&cursor=eyJ2IjoxLCJtIjoibWVyY2hhbnQtNDIi... HTTP/1.1
Host: localhost:8080
Accept: application/json
```

### High-level purpose

Lists a merchant's projected payments in stable descending creation order using keyset pagination rather than
offset pagination.

### Page response

```json
{
  "items": [
    {
      "paymentId": "6be67282-0872-493a-b0dd-1f5cc2e1ab88",
      "merchantId": "merchant-42",
      "orderId": "order-1001",
      "amountCents": 12500,
      "capturedCents": 12500,
      "refundedCents": 2500,
      "netSettledCents": 10000,
      "currency": "USD",
      "status": "PARTIALLY_REFUNDED",
      "lastEventType": "PaymentPartiallyRefunded",
      "lastVersion": 3,
      "createdAt": "2026-12-23T16:00:00Z",
      "updatedAt": "2026-12-23T16:10:00Z",
      "projectedAt": "2026-12-23T16:10:01Z"
    }
  ],
  "nextCursor": "opaque-versioned-cursor",
  "hasNextPage": true
}
```

### Detailed step-by-step flow

1. Validate `merchantId`, `limit`, and cursor:
   - default limit: 20;
   - allowed range: 1-100;
   - invalid or tampered cursor: `400 REQUEST_VALIDATION_FAILED`.
2. Decode the opaque versioned cursor to `(createdAt, paymentId)`.
3. Execute the first page:
   ```sql
   SELECT payment_id, merchant_id, order_id, amount_cents,
          captured_cents, refunded_cents, net_settled_cents,
          currency, status, last_event_type, last_version,
          created_at, updated_at, projected_at
   FROM read_model.payment_summary_view
   WHERE merchant_id = ?
   ORDER BY created_at DESC, payment_id DESC
   LIMIT ?;
   ```
4. Execute later pages with the keyset predicate:
   ```sql
   SELECT payment_id, merchant_id, order_id, amount_cents,
          captured_cents, refunded_cents, net_settled_cents,
          currency, status, last_event_type, last_version,
          created_at, updated_at, projected_at
   FROM read_model.payment_summary_view
   WHERE merchant_id = ?
     AND (created_at, payment_id) < (?, ?)
   ORDER BY created_at DESC, payment_id DESC
   LIMIT ?;
   ```
5. Fetch `limit + 1` rows internally:
   - discard the extra row;
   - set `hasNextPage = true`;
   - build `nextCursor` from the last returned row.
6. Read only the read-model schema. Offset pagination is not used.
7. A cursor is bound to the merchant and a versioned cursor format; switching merchants with the same cursor is
   rejected.

---

## Internal Outbox Relay Flow

The relay is a background flow rather than a public API, but its database behavior is part of the service contract.

### Claim and process

```mermaid
sequenceDiagram
    autonumber
    participant S as Scheduler
    participant O as write_model.outbox_events
    participant P as PaymentEventProjector
    participant V as read_model.payment_summary_view

    S->>O: SELECT due PENDING rows FOR UPDATE SKIP LOCKED
    loop each claimed event
        S->>P: project full-state payload
        P->>V: atomic version-guarded upsert
        P-->>S: projection complete
        S->>O: UPDATE status = PUBLISHED
    end
    S-->>S: COMMIT batch transaction
```

Claim query:

```sql
SELECT id, aggregate_type, aggregate_id, event_type,
       aggregate_version, payload, status, retry_count,
       next_attempt_at, created_at, published_at
FROM write_model.outbox_events
WHERE status = 'PENDING'
  AND next_attempt_at <= ?
ORDER BY next_attempt_at, created_at, id
FOR UPDATE SKIP LOCKED
LIMIT ?;
```

Successful delivery:

```sql
UPDATE write_model.outbox_events
SET status = 'PUBLISHED',
    published_at = ?
WHERE id = ?
  AND status = 'PENDING';
```

Failed delivery:

```sql
UPDATE write_model.outbox_events
SET retry_count = ?,
    status = ?,
    next_attempt_at = ?
WHERE id = ?
  AND status = 'PENDING';
```

When retry count reaches `MAX_RETRIES`, `status` becomes `DEAD_LETTER`.

### Projection guard

```sql
INSERT INTO read_model.payment_summary_view (
    payment_id, merchant_id, order_id, amount_cents,
    captured_cents, refunded_cents, net_settled_cents,
    currency, status, last_event_type, last_version,
    created_at, updated_at, projected_at
)
VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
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

The version predicate makes duplicate and older event payloads safe. The outbox row can still be marked `PUBLISHED`
when the upsert updates zero rows because an equal/newer version is already projected.

## Metrics and Operational Queries

| Gauge | Database operation or definition |
|---|---|
| `outbox.pending.count` | `SELECT COUNT(*) FROM write_model.outbox_events WHERE status = 'PENDING'` |
| `outbox.dead_letter.count` | `SELECT COUNT(*) FROM write_model.outbox_events WHERE status = 'DEAD_LETTER'` |
| `outbox.lag.seconds` | Current time minus minimum `created_at` among pending rows; zero when none |

Metrics must use bounded, low-frequency polling and should not query inside the main command request path.

## API Verification Matrix

| Scenario | Request payload | Expected result |
|---|---|---|
| Authorize a valid payment | `{"merchantId":"merchant-42","orderId":"order-1001","amountCents":12500,"currency":"USD","idempotencyKey":"merchant-42:order-1001"}` | `202`; payment plus one `PENDING` outbox row |
| Repeat same authorization | The identical authorization JSON payload | `202`; same version; no additional outbox row |
| Reuse key with different amount | `{"merchantId":"merchant-42","orderId":"order-1001","amountCents":15000,"currency":"USD","idempotencyKey":"merchant-42:order-1001"}` | `409 IDEMPOTENCY_CONFLICT` |
| Capture using correct version | `{"expectedVersion":1}` | `202`; `CAPTURED` command state; version incremented |
| Replay capture with stale version | `{"expectedVersion":1}` after version 2 is committed | `409 OPTIMISTIC_CONCURRENCY_CONFLICT` |
| Refund part of a captured payment | `{"expectedVersion":2,"refundedCents":2500}` | `202`; `PARTIALLY_REFUNDED` and version incremented |
| Refund all remaining captured funds | `{"expectedVersion":3,"refundedCents":10000}` after the 2,500-cent refund | `202`; `REFUNDED` |
| Refund more than captured | `{"expectedVersion":2,"refundedCents":12501}` for a 12,500-cent payment | `422 PAYMENT_DOMAIN_VIOLATION`; no writes |
| Cancel an authorized payment | `{"expectedVersion":1}` | `202`; `CANCELLED` and version incremented |
| Cancel a captured payment | `{"expectedVersion":2}` | `422 PAYMENT_DOMAIN_VIOLATION`; no writes |
| Query immediately after command | `GET /api/v1/queries/payments/{paymentId}`; no request body | `200` after projection or temporarily `404` while pending |
| List the first merchant page | `GET /api/v1/queries/payments?merchantId=merchant-42&limit=20`; no request body | `200` with projected payments and optional `nextCursor` |
| List the next merchant page | Previous `cursor` plus the same `merchantId` and `limit`; no request body | `200` with the next keyset page |
| Deliver an old event after newer version | Outbox payload with `aggregateVersion` lower than the existing `lastVersion` | Newer projection remains unchanged |
| Deliver the same event twice | Identical outbox payload and `aggregateVersion` delivered twice | Projection and version remain unchanged |
| Exceed relay retry limit | A `PENDING` outbox row with `retryCount = MAX_RETRIES - 1` that fails again | Outbox row becomes `DEAD_LETTER` |
