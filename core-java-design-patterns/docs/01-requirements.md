# Order Processing System Requirements

## Purpose

Build a runnable Java 21+ and Spring Boot 4.2.1 reference application that demonstrates all 23
Gang-of-Four design patterns in one cohesive order-processing flow. The system owns the `order`,
`inventory`, and `payment` domains and supports checkout, retrieval, validation, payment compensation,
and lifecycle transitions.

The application is an educational backend, not a production commerce platform. It prioritizes explicit
pattern boundaries, deterministic behavior, and focused automated tests over infrastructure breadth.

## Functional Requirements

### Order capabilities

- Create an order containing one or more products and nested bundles.
- Assign every order a unique, monotonically increasing or sortable identifier.
- Calculate line, bundle, subtotal, discount, tax, and final totals with exact decimal arithmetic.
- Apply a selected discount strategy and optional promotional expressions.
- Validate the request, catalog availability, inventory quantity, regional rules, and fraud policy.
- Store an immutable memento before payment so a failed checkout can restore or compensate state.
- Enforce valid state transitions:
  - `PENDING -> PAID`
  - `PAID -> SHIPPED`
  - `PENDING|PAID -> CANCELLED`
  - terminal or otherwise unsupported transitions are rejected.
- Retrieve an order by identifier.
- Generate an invoice, receipt, or packing slip for the applicable order state and region.

### Inventory capabilities

- Resolve product metadata through a guarded catalog proxy.
- Reuse shared product specifications rather than duplicating immutable metadata.
- Reserve inventory for each concrete leaf item in an order.
- Roll back all successful reservations when a later checkout step fails.
- Publish reservation, release, and availability facts for observers.

### Payment capabilities

- Charge an approved order through a composable payment processor.
- Support logging, retry, and auditing/encryption decorators without changing the core processor contract.
- Adapt an order charge to a deterministic legacy ERP-compatible interface.
- Refund or compensate a charge when post-payment processing fails.
- Reject deterministic failure inputs for testable error paths.

### Pattern behavior

Every listed GoF pattern must participate in a real checkout, read, failure, or document-generation flow.
Pattern demonstration code must not be a disconnected sample:

| Category | Patterns |
|---|---|
| Creational | Builder, Factory Method, Abstract Factory, Singleton, Prototype |
| Structural | Facade, Adapter, Decorator, Proxy, Composite, Bridge, Flyweight |
| Behavioral | Strategy, Chain of Responsibility, State, Command, Observer, Mediator, Template Method, Iterator, Visitor, Memento, Interpreter |

### Roles and isolation

- This initial version has no authentication or tenant model.
- Requests are treated as belonging to one local demo tenant.
- Production use would require an authenticated customer/operator identity and tenant isolation.

### Edge cases

- Empty line items or non-positive quantities are rejected with `400 Bad Request`.
- Missing products, inventory shortages, unsupported regions, invalid promotions, and policy failures return `400`.
- A missing order returns `404 Not Found`.
- Payment rejection and conflicting state transitions return `409 Conflict`.
- Duplicate checkout keys return the original order without repeating reservations or payment.
- A checkout failure releases reservations made by the current attempt and records the restored order state.
- Bundle iteration must flatten nested components without exposing the aggregate's mutable collections.
- Monetary values must reject `NaN`, negative totals, and unsupported scale.

## Frontend Requirements

No frontend is in scope for this phase. OpenAPI and `curl` examples are the primary interaction surfaces.
An optional future UI would add create-order, order-detail, loading, empty, validation, and conflict states.

## Non-Functional Requirements

| Attribute | Target |
|---|---|
| Availability | Single-process local educational runtime; restart-safe behavior is not required |
| Latency | p95 under 250 ms for local checkout excluding simulated retries |
| Throughput | At least 20 concurrent requests against in-memory repositories without data loss |
| Concurrency | Thread-safe repositories, registries, caches, and identifier generation |
| Monetary correctness | `BigDecimal`; no floating-point values for money |
| Observability | Correlation ID, structured logs, health/metrics endpoints, and command outcome metrics |
| Security | No field injection, no secrets, no logging of payment credentials or raw customer data |
| Validation | Jakarta Validation plus domain invariants |
| Testability | Deterministic failures selected by documented test payment tokens |
| Documentation | Public classes/methods documented and all 23 patterns indexed in the project README |

## Local vs. Cloud Parity Matrix

| Concern | Local implementation | Production implementation | Parity |
|---|---|---|---|
| API | Spring MVC endpoints | Same API behind gateway | Identical |
| Persistence | Thread-safe in-memory repositories | Relational database in a later iteration | Contract-aligned |
| Database migrations | Not required while in-memory | Flyway-managed relational schema | Deferred |
| Inventory | Deterministic in-process service | Dedicated service or datastore | Domain contract |
| Payment | Deterministic processor plus decorators | Payment gateway adapter | Adapter contract |
| ERP | Legacy in-memory adapter | External ERP connector | Adapter contract |
| Catalog cache | In-process bounded cache | Distributed cache | Behavior-aligned |
| Events | In-process Spring events | Message broker/outbox | Event contract |
| Notifications | Deterministic document/channel bridge | Email/SMS/webhook providers | Bridge contract |
| Observability | Logs and Actuator | Logs, metrics, tracing backend | Actuator aligned |
| Secrets | Environment variables | Managed secret store | Configuration pattern |

## Acceptance Criteria

- A multi-item checkout containing a bundle succeeds with `201 Created`.
- An invalid or unavailable order is rejected with `400 Bad Request` and no side effects.
- A simulated payment rejection returns `409 Conflict`, restoring the pending order snapshot and releasing
  inventory.
- A later checkout failure after successful charge triggers refund compensation.
- Invalid order state transitions return `409 Conflict`.
- An existing order can be retrieved with `200 OK`; an unknown ID returns `404 Not Found`.
- Unit and integration tests execute through `./gradlew test`.
- The project README maps every GoF pattern to concrete production classes.

