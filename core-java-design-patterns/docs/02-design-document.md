# Order Processing Design Document

## Decision Summary

Build one modular Spring Boot application with package-by-feature boundaries. Use synchronous orchestration
for the educational happy path, synchronous compensation for failed checkout, and in-process events for
observer demonstrations. Keep each external-system integration behind a narrow interface so later
infrastructure can be changed without moving domain logic.

Alternatives considered:

| Alternative | Reason not selected |
|---|---|
| Microservices for order, inventory, and payment | Adds deployment and consistency concerns that obscure pattern behavior |
| One technical-layer package for all code | Weakens feature ownership and makes pattern responsibilities harder to follow |
| Relational persistence initially | Adds setup cost without improving the design-pattern learning objective |
| Direct hardcoded third-party calls | Makes deterministic testing and compensation behavior unreliable |

## Project Layout

All backend implementation and Gradle artifacts will live in:

```text
core-java-design-patterns/
├── docs/
├── README.md
├── CHANGELOG.md
└── backend-service/
    ├── build.gradle
    ├── settings.gradle
    ├── gradlew
    ├── gradle/
    └── src/
```

The Java root package is `com.company.orderplatform`. Feature-first ownership is mandatory:

```text
com.company.orderplatform
├── common
├── order
│   ├── command
│   ├── controller
│   ├── domain
│   ├── dto
│   ├── event
│   ├── exception
│   ├── factory
│   ├── mapper
│   ├── service
│   ├── strategy
│   ├── validation
│   └── visitor
├── inventory
│   ├── dto
│   ├── flyweight
│   ├── proxy
│   └── service
└── payment
    ├── adapter
    ├── decorator
    ├── dto
    └── service
```

## Architectural Separation

```mermaid
flowchart LR
    C["REST Controller<br/>transport and HTTP"] --> F["OrderCheckoutFacade<br/>single entry point"]
    F --> M["OrderWorkflowMediator<br/>cross-domain coordination"]
    M --> V["Validation and Policy<br/>chain, strategy, interpreter"]
    M --> I["Inventory Service<br/>reserve and release"]
    M --> P["Payment Service<br/>charge and refund"]
    M --> R["Order Service / Store<br/>state and retrieval"]
    M --> E["Spring Event Publisher<br/>observer boundary"]
    M --> D["Document and Notification<br/>factory and bridge"]
```

- Controllers own HTTP mapping only.
- The facade owns the externally visible checkout operation.
- The template workflow fixes checkout stage order.
- The mediator coordinates peer domains without injecting domain services into one another.
- Services own business rules and transactional-style in-memory atomicity.
- Repositories are accessed only by services.
- Immutable DTO records cross the HTTP boundary; domain objects are not returned directly.

## Core Domain Model

### Order aggregate

| Type | Key fields and responsibilities |
|---|---|
| `Order` | ID, idempotency key, customer reference, region, composite root, state, totals, audit timestamps |
| `OrderLineComponent` | Composite contract for name, quantity, total, weight, iteration, and visitor acceptance |
| `OrderLineItem` | Leaf containing product ID, flyweight specification, quantity, and unit price |
| `OrderBundle` | Composite containing child lines and optional bundle discount |
| `OrderMemento` | Immutable snapshot of state and lifecycle data before a risky operation |
| `OrderState` | Closed state model with transition rules |
| `PaymentResult` | Deterministic charge/refund outcome |
| `InventoryReservation` | Reservation identifier, product quantities, and reversible command metadata |

### Data schemas

The in-memory model is shaped to map cleanly to future relational tables:

| Entity | Keys | Constraints and indexes |
|---|---|---|
| `orders` | PK `id`; unique `idempotency_key` | state enum, non-negative totals, region, version |
| `order_lines` | PK `id`; FK `order_id`; nullable `parent_bundle_id` | positive quantity, tree order index |
| `products` | PK `product_id` | unique SKU, positive weight, active flag |
| `reservations` | PK `reservation_id`; unique composite `(order_id, product_id)` | positive quantity, reservation state |
| `payments` | PK `payment_id`; unique `order_id` for one active charge | amount, currency, status, idempotency key |
| `order_events` | PK `event_id`; FK `order_id` | event type, payload, creation time |

### In-memory stores

- `ConcurrentHashMap<String, Order>` stores orders.
- `ConcurrentHashMap<String, ReservationBucket>` stores inventory reservations.
- `ConcurrentHashMap<String, ProductSpec>` is the flyweight pool.
- Catalog lookup cache entries use a bounded maximum and expiry policy.
- State mutation is synchronized at the aggregate or command boundary to prevent partial updates.

## Consistency and Synchronization

The local checkout is a saga-like sequence implemented as commands:

1. Validate and build the aggregate.
2. Capture the order memento.
3. Reserve all inventory.
4. Charge payment.
5. Transition the order to `PAID`.
6. Generate required documents and publish events.

If any step fails:

- Undo executed commands in reverse order.
- Refund a successful payment when a later step failed.
- Release successfully reserved inventory.
- Restore the memento snapshot.
- Emit a failed-checkout event containing only safe operational metadata.

The in-memory implementation guarantees atomicity within one process through locking around the order
checkout key. A future database implementation must use transactions for the aggregate and the
transactional outbox for event publication. Payment and external ERP calls still require idempotency keys.

## Pattern Responsibilities

| Pattern | Responsibility in checkout |
|---|---|
| Builder | Validates and constructs complex `Order` trees |
| Factory Method | Creates invoice, receipt, or packing-slip generators |
| Abstract Factory | Creates region-compatible tax, payment, and shipping components |
| Singleton | Supplies one Spring-managed ID generator and flyweight registry |
| Prototype | Clones reusable `OrderTemplate` definitions |
| Facade | Exposes `checkout` and lookup through one service |
| Adapter | Converts domain data to the legacy ERP contract |
| Decorator | Composes logging, retry, and audit behavior around payment |
| Proxy | Guards and caches catalog reads |
| Composite | Represents items and recursively nested bundles |
| Bridge | Separates order documents/notifications from delivery formats/channels |
| Flyweight | Shares immutable product and currency specifications |
| Strategy | Selects percentage, fixed, tier, or no-discount calculation |
| Chain of Responsibility | Runs request, inventory, regional, and fraud validations |
| State | Enforces order lifecycle transitions |
| Command | Encapsulates reserve, charge, and refund with compensation |
| Observer | Reacts to lifecycle events for inventory, analytics, and notifications |
| Mediator | Coordinates order, inventory, payment, document, and event peers |
| Template Method | Fixes invariant checkout sequencing with customizable hooks |
| Iterator | Flattens composite trees without exposing internal collections |
| Visitor | Computes taxes, summaries, and exports over the order tree |
| Memento | Captures and restores lifecycle data on failure |
| Interpreter | Evaluates constrained promotional/routing expressions |

## API Contracts

### `POST /api/v1/orders`

Success: `201 Created`.

```json
{
  "idempotencyKey": "checkout-123",
  "customerReference": "customer-demo",
  "region": "US",
  "paymentToken": "token-approved",
  "promotionExpression": "VIP AND SUBTOTAL_GE 100",
  "lines": [
    {
      "type": "ITEM",
      "productId": "SKU-BOOK",
      "quantity": 2
    },
    {
      "type": "BUNDLE",
      "name": "Desk bundle",
      "children": [
        {
          "type": "ITEM",
          "productId": "SKU-KEYBOARD",
          "quantity": 1
        }
      ]
    }
  ]
}
```

Response:

```json
{
  "orderId": "ORD-0000000000000000001",
  "state": "PAID",
  "subtotal": "129.98",
  "discount": "10.00",
  "tax": "9.60",
  "total": "129.58",
  "paymentId": "PAY-0000000000000000001",
  "createdAt": "2026-12-30T10:00:00Z"
}
```

### `GET /api/v1/orders/{orderId}`

Success: `200 OK`; the response includes order state, monetary summary, and a flattened item summary.

### Error model

All errors use the same immutable shape:

```json
{
  "timestamp": "2026-12-30T10:00:00Z",
  "status": 400,
  "errorCode": "ORDER_VALIDATION_FAILED",
  "message": "Quantity must be greater than zero",
  "path": "/api/v1/orders",
  "correlationId": "6be9b63a-0e1c-4f0e-aedc-bf98fc83f2dc"
}
```

| Condition | Status | Error code |
|---|---:|---|
| Bean validation or domain validation | 400 | `ORDER_VALIDATION_FAILED` |
| Product/region unsupported | 400 | `ORDER_CONFIGURATION_INVALID` |
| Order not found | 404 | `ORDER_NOT_FOUND` |
| Payment rejected or compensation conflict | 409 | `PAYMENT_FAILED` |
| Invalid order state transition | 409 | `INVALID_ORDER_STATE` |
| Unexpected failure | 500 | `INTERNAL_ERROR` |

## Operations and Security

- Propagate `X-Correlation-Id` from the request or generate one.
- Place the correlation ID in MDC and the structured JSON log context.
- Never log full payment tokens, ERP payloads, or customer-identifying data.
- Expose Spring Boot Actuator health and metrics only on the documented local port.
- Keep all port and adapter settings configurable through environment variables.
- Add retry only around failures explicitly marked transient.
- Apply a least-privilege IAM matrix if production adapters or cloud storage are added later.

## Failure and Resilience Strategy

| Failure | Response | Compensation |
|---|---|---|
| Validation | `400` | None |
| Inventory shortage | `400` | Release any reservations already completed |
| Payment rejection | `409` | Release reservations and restore memento |
| Document generation after charge | `409` | Refund charge, release inventory, restore memento |
| Duplicate checkout key | Existing `201` result is replayed | No duplicate side effects |
| Invalid lifecycle operation | `409` | No state change |
| Unexpected command failure | `500` | Best-effort reverse command log, fail loudly |

## Testing Strategy

- Service tests cover builder, workflow, strategies, state transitions, and compensation.
- Focused pattern tests cover composite/iterator/visitor and interpreter evaluation.
- `@WebMvcTest` verifies endpoint status and standardized errors.
- `@SpringBootTest` verifies multi-item checkout and end-to-end rollback.
- Mockito verifies observer and adapter interactions where real side effects are undesirable.
- Payment tokens such as `token-declined` and `token-transient` provide deterministic failure scenarios.

