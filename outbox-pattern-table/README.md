# Transactional Outbox (polling table) — Spring Boot + DynamoDB + SQS on Floci

Order-service example of the transactional outbox pattern.
This folder implements the **polling outbox table** variant only. The CDC variant (DynamoDB Streams + EventBridge Pipes)
lives in [`../outbox-pattern-cdc`](../outbox-pattern-cdc).

## The problem

Placing an order must (1) save the order and (2) tell other services about it. Writing to DynamoDB and then sending
to SQS is a dual write: if the app crashes between the two, the order exists but nobody hears about it (or the message
goes out for an order that was never saved).

## Decision: problem / alternatives / chosen approach

- **Problem:** Publish a payment event atomically with an order without exposing a dual-write crash window.
- **Alternatives:** CDC from a table stream, or publish to SQS before/after the database write and accept rollback gaps.
- **Chosen approach:** Write the order and an explicit outbox row in one DynamoDB transaction; a sharded scheduled relay
  sends READY rows to SQS, retries failures, and exposes SENT/DEAD lifecycle state.

## How it works

```mermaid
flowchart LR
    UI[React UI] -->|POST order| OS[OrderService]
    OS -->|one transaction| ORD[(DynamoDB orders)]
    OS -->|one transaction| OUT[(DynamoDB outbox)]
    RELAY[Scheduled OutboxRelay] -->|poll READY by shard| OUT
    RELAY -->|PaymentEvent| SQS[SQS]
    SQS --> PL[PaymentListener]
    PL -->|conditional transaction| ORD
    PL --> PROC[(processed-events table)]
```

```
 React UI ──POST /api/orders──▶ OrderService
                                  │  one DynamoDB transaction (transactWriteItems)
                                  ├─▶ orders          {orderId, status=PENDING}
                                  └─▶ outbox_events   {eventId, status=READY, nextAttemptAt=now, payload}

 OutboxRelay (@Scheduled, every 5 s)
   for shard 0..3: query GSI aggregationTypeStatus-index
                   where aggregationTypeStatus = "Order#READY#<shard>" and nextAttemptAt <= now
     ├─ send PaymentEvent{eventId, orderId, amount} ──▶ SQS from-order-to-payment-queue
     │     ok    → status=SENT, ttl=now+1d
     │     error → attempts+1, nextAttemptAt=now+60s; after 3 attempts status=DEAD
     └─ every status write is conditional on status = READY (safe with several relay instances)

 PaymentListener (@SqsListener)
   one DynamoDB transaction:
     put processed_events{eventId}  if attribute_not_exists(eventId)   ← duplicate messages stop here
     update orders status=PAID      if status = PENDING
```

Delivery is **at-least-once**: if the SQS send succeeds but the status update fails, the relay sends the event again.
The listener is idempotent because of the `processed_events` table.

READY events are spread over 4 shards (`floorMod(eventId.hashCode(), 4)`) so one busy aggregate type does not pile up
in a single hot GSI partition. DEAD events all go to shard 0; they are never polled.

## Layout

| Folder | What |
|---|---|
| `terraform/` | DynamoDB tables `orders`, `outbox_events` (+ GSI, TTL), `processed_events`; SQS queue + DLQ. AWS provider pointed at Floci. |
| `order-service/` | Java 21, Spring Boot 3.5, Gradle (Groovy DSL), Spring Cloud AWS 3.4 (SQS + DynamoDB enhanced client), Lombok `@Slf4j`. Port **8090**. |
| `frontend/` | React 19 + TypeScript + Vite. Port **5174**, proxies `/api` to 8090. |

Ports differ from `file-upload-demo` (8080/5173), so both demos can run at the same time.

## Prerequisites

- Floci on port 4566 (`docker run -d --name floci -p 4566:4566 floci/floci:latest`)
- Terraform 1.6+, JDK 21, Node 20+
- Docker (only for the backend integration test, which starts its own Floci container)

## Run

```bash
# 1. Infrastructure in Floci
cd outbox-pattern-table/terraform
terraform init
terraform apply

# 2. Backend (separate terminal)
cd outbox-pattern-table/order-service
./gradlew bootRun

# 3. UI (separate terminal)
cd outbox-pattern-table/frontend
npm install
npm run dev
```

Open http://localhost:5174 and place an order. Within ~5 s its outbox event goes **READY → SENT** and the order
**PENDING → PAID**. Tick **Simulate SQS failure** to watch an event retry every 60 s and end as **DEAD** after 3
attempts (the order stays PENDING). Hover a status badge to see the last error.

Floci keeps data in memory by default: after a Floci restart the tables and queue are gone, but Terraform's state
still lists them. Recreate them with:

```bash
rm -f terraform.tfstate terraform.tfstate.backup && terraform apply
```

## API

| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/api/orders` | `{bookIsbn, price, simulateFailure}` | 201 `Order` |
| GET | `/api/orders` | — | newest 100 orders |
| GET | `/api/outbox-events` | — | newest 100 outbox events |

## Configuration (`order-service/src/main/resources/application.yml`)

| Property | Default | Notes |
|---|---|---|
| `spring.cloud.aws.endpoint` | `http://localhost:4566` | Remove for real AWS |
| `app.outbox.poll-interval` | `5s` | Delay between relay runs |
| `app.outbox.max-attempts` | `3` | Failed sends before DEAD |
| `app.outbox.retry-delay` | `60s` | Wait before retrying a failed event |
| `app.outbox.shard-count` | `4` | READY partitions in the GSI |
| `app.outbox.sent-ttl` | `1d` | SENT rows expire via DynamoDB TTL |
| `app.outbox.page-size` | `100` | GSI query page size |
| `app.tables.*`, `app.sqs.payment-queue` | match `terraform/variables.tf` | |
| `logging.level.com.example.outbox` | `DEBUG` | Logs every order, relay transition and payment |

## Tests

```bash
cd outbox-pattern-table/order-service && ./gradlew test   # unit + WebMvc + end-to-end IT (Testcontainers Floci)
cd outbox-pattern-table/frontend && npm test              # Vitest
```

The integration test creates the tables and queue with the AWS SDK (mirroring `terraform/`), then checks: an order is
published and PAID; a failing event retries and ends DEAD; a duplicate payment event is applied once.

## Demo limitations

- `GET` endpoints scan whole tables; fine for a demo, not for production.
- The simulate-failure flag is stored on the outbox event; it only exists to demo retries.
- DEAD events are never replayed; production would alert on them and offer a replay tool.
- The listener drops events for orders that are missing or not PENDING (logged as a warning) instead of retrying.
- No authentication.
