# Transactional Outbox (CDC) — Spring Boot + DynamoDB Streams + EventBridge Pipes + SQS on Floci

Order-service example of the transactional outbox pattern, CDC variant.
The polling-table variant lives in [`../outbox-pattern-table`](../outbox-pattern-table).

## The problem

Placing an order must (1) save the order and (2) tell other services about it. Writing to DynamoDB and then sending
to SQS is a dual write: if the app crashes between the two, the order exists but nobody hears about it (or the message
goes out for an order that was never saved). DynamoDB and SQS cannot share a transaction.

## How it works

With change data capture there is **no outbox table and no relay code**. The table's own change log is the outbox:

```
 React UI ──POST /api/orders──▶ OrderService
                                  │  one plain PutItem (no transaction, no SQS call)
                                  └─▶ cdc_orders {orderId, bookIsbn, price, status=PENDING}
                                            │
                                            │  DynamoDB Stream (NEW_AND_OLD_IMAGES)
                                            ▼
                         EventBridge Pipe  cdc-order-inserts-to-sqs
                           source  : cdc_orders stream, TRIM_HORIZON, batch 1, 3 retries → pipe DLQ
                           filter  : {"eventName": ["INSERT"]}        ← MODIFY (status=PAID) is ignored
                           template: {"eventId": <$.eventID>,
                                      "orderId": <$.dynamodb.NewImage.orderId.S>,
                                      "amount":  <$.dynamodb.NewImage.price.N>}
                                            │
                                            ▼
                         SQS cdc-from-order-to-payment-queue  (3 receives → DLQ)
                                            │
 PaymentListener (@SqsListener)  ◀──────────┘
   one DynamoDB transaction:
     put cdc_processed_events{eventId}  if attribute_not_exists(eventId)   ← duplicates stop here
     update cdc_orders status=PAID      if status = PENDING
```

The event exists only once the write has committed, so it cannot be lost or published for an unsaved order.
Delivery is still **at-least-once** (Pipe retries, SQS redelivery), so the listener dedupes on the stream record's
`eventID`, which is unique per item change and stays the same across retries.

### CDC vs polling table

| | CDC (this folder) | Polling table |
|---|---|---|
| Application code | one `PutItem` | transaction + outbox entity + scheduled relay + sharding |
| Relay | managed (Pipe), scales with the stream | your `@Scheduled` job |
| Event shape | derived from the item change (input template) | any domain event you choose |
| Lifecycle visibility | none per event (Pipe metrics, DLQ) | READY / SENT / DEAD per row |
| Retention | stream keeps records 24 h | until TTL |

## Layout

| Folder | What |
|---|---|
| `terraform/` | DynamoDB `cdc_orders` (stream on) and `cdc_processed_events`; SQS queue + DLQ; pipe DLQ; IAM role; EventBridge Pipe. AWS provider pointed at Floci. |
| `order-service-cdc/` | Java 21, Spring Boot 3.5, Gradle (Groovy DSL), Spring Cloud AWS 3.4 (SQS + DynamoDB enhanced client), Lombok `@Slf4j`. Port **8091**. |
| `frontend/` | React 19 + TypeScript + Vite. Port **5175**, proxies `/api` to 8091. |

Ports and resource names (`cdc_` / `cdc-` prefix) differ from `file-upload-demo` (8080/5173) and
`outbox-pattern-table` (8090/5174), so all demos can share one Floci and run at the same time.

## Prerequisites

- Floci on port 4566 (`docker run -d --name floci -p 4566:4566 floci/floci:latest`)
- Terraform 1.6+, JDK 21, Node 20+
- Docker (also used by the backend integration test, which starts its own Floci container)

## Run

```bash
# 1. Infrastructure in Floci
cd outbox-pattern-cdc/terraform
terraform init
terraform apply

# 2. Backend (separate terminal)
cd outbox-pattern-cdc/order-service-cdc
./gradlew bootRun

# 3. UI (separate terminal)
cd outbox-pattern-cdc/frontend
npm install
npm run dev
```

Open http://localhost:5175 and place an order. Within a second or so it goes **PENDING → PAID**; the
"Time to PAID" column shows the stream → Pipe → SQS → listener latency.

Or with curl:

```bash
curl -s -XPOST localhost:8091/api/orders -H 'Content-Type: application/json' -d '{"bookIsbn":"978-1","price":42.5}'
curl -s localhost:8091/api/orders/<orderId>
```

Inspect or pause the relay with the AWS CLI:

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1
aws --endpoint-url http://localhost:4566 pipes describe-pipe --name cdc-order-inserts-to-sqs
aws --endpoint-url http://localhost:4566 pipes stop-pipe  --name cdc-order-inserts-to-sqs   # orders stay PENDING
aws --endpoint-url http://localhost:4566 pipes start-pipe --name cdc-order-inserts-to-sqs   # backlog drains
```

Floci keeps data in memory by default: after a Floci restart the resources are gone, but Terraform's state still
lists them. Recreate them with:

```bash
rm -f terraform.tfstate terraform.tfstate.backup && terraform apply
```

## API

| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/api/orders` | `{bookIsbn, price}` | 201 `Order` |
| GET | `/api/orders` | — | newest 100 orders |
| GET | `/api/orders/{orderId}` | — | `Order`, or 404 |

## Configuration (`order-service-cdc/src/main/resources/application.yml`)

| Property | Default | Notes |
|---|---|---|
| `spring.cloud.aws.endpoint` | `http://localhost:4566` | Remove for real AWS |
| `app.tables.orders` | `cdc_orders` | Stream-enabled source of the Pipe |
| `app.tables.processed-events` | `cdc_processed_events` | Listener idempotency markers |
| `app.sqs.payment-queue` | `cdc-from-order-to-payment-queue` | Target of the Pipe |
| `logging.level.com.example.outboxcdc` | `DEBUG` | Logs every order and payment |

Names must match `terraform/variables.tf`. The Pipe's input template reads the item attributes `orderId` and
`price`: renaming them in `Order` breaks the message mapping.

## Tests

```bash
cd outbox-pattern-cdc/order-service-cdc && ./gradlew test   # unit + WebMvc + end-to-end IT (Testcontainers Floci)
cd outbox-pattern-cdc/frontend && npm test              # Vitest
```

The integration test creates the stream-enabled table, the queue and the Pipe with the AWS SDK (mirroring
`terraform/`), then checks that an order placed through the service is relayed by the Pipe and becomes PAID, and that
a duplicated payment event is applied exactly once.

## Demo limitations

- `GET /api/orders` scans the whole table; fine for a demo, not for production.
- The IAM role and policy are created for realism; Floci does not enforce them.
- Stream records older than 24 h are gone: if the Pipe is stopped longer than that, events are lost.
- The pipe DLQ and consumer DLQ are not monitored or replayed; production would alert on them.
- The listener drops events for orders that are missing or not PENDING (logged as a warning) instead of retrying.
- No authentication.
