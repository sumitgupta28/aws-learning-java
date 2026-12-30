# Core Java Design Patterns — Order Processing

A runnable Java 25 and Spring Boot 4.2.1 reference application that uses all 23 GoF design patterns
in one cohesive `order`, `inventory`, and `payment` checkout flow.

## Decision

| Problem | Alternatives | Chosen approach |
|---|---|---|
| Demonstrate patterns as a system | Disconnected snippets; microservices | One modular Spring Boot application with package-by-feature boundaries |
| Keep checkout deterministic | Real payment and ERP dependencies | In-process adapters with command compensation |
| Explain pattern roles | Pattern-focused class names only | Pattern names, responsibilities, runtime flow, and tests documented together |

## Architecture

```mermaid
flowchart LR
    Client["REST Client"] --> Controller["Order Controller"]
    Controller --> Facade["Checkout Facade"]
    Facade --> Workflow["Template Checkout Workflow"]
    Workflow --> Validation["Validation Chain"]
    Workflow --> Mediator["Workflow Mediator"]
    Mediator --> Inventory["Inventory / Proxy / Flyweight"]
    Mediator --> Payment["Payment / Decorators / Adapter"]
    Mediator --> Order["Order / State / Memento / Composite"]
    Mediator --> Events["Observer Events / Bridge"]
```

## Checkout Flow

```mermaid
sequenceDiagram
    actor Client
    participant API as OrderController
    participant F as OrderCheckoutFacade
    participant W as CheckoutWorkflow
    participant M as OrderWorkflowMediator
    participant I as InventoryService
    participant P as PaymentProcessor
    Client->>API: POST /api/v1/orders
    API->>F: checkout
    F->>W: execute template
    W->>M: coordinate
    M->>I: Reserve command
    M->>P: Charge command
    alt payment or post-payment failure
        M->>P: Refund command
        M->>I: Release reservation
        M->>M: Restore memento
    else success
        M->>M: Transition PENDING to PAID
        M->>Client: 201 Created
    end
```

## Pattern Map

| # | Pattern | Primary implementation | Runtime role |
|---:|---|---|---|
| 1 | Builder | `OrderBuilder` | Validates and constructs an order aggregate |
| 2 | Factory Method | `DocumentGeneratorFactory` | Creates invoice or packing-slip documents |
| 3 | Abstract Factory | `RegionalFulfillmentFactory` | Creates matching US/EU tax, payment, and shipping families |
| 4 | Singleton | `SnowflakeIdGenerator`, `ProductSpecFlyweightFactory` | Shared Spring-managed registries |
| 5 | Prototype | `OrderTemplate.cloneOrder` | Clones preconfigured line trees |
| 6 | Facade | `OrderCheckoutFacade` | Single checkout and lookup entry point |
| 7 | Adapter | `LegacyErpAdapter` | Converts orders to a legacy payload |
| 8 | Decorator | `LoggingPaymentDecorator`, `RetryPaymentDecorator`, `AuditPaymentDecorator` | Composes payment concerns |
| 9 | Proxy | `CachedCatalogProxy` | Guards and caches catalog reads |
| 10 | Composite | `OrderLineComponent`, `OrderBundle`, `OrderLineItem` | Recursive item/bundle totals |
| 11 | Bridge | `OrderNotification`, `NotificationChannel` | Separates message abstraction and delivery |
| 12 | Flyweight | `ProductSpecFlyweightFactory` | Shares immutable product metadata |
| 13 | Strategy | sealed `DiscountStrategy` | Selects percentage or fixed discounts |
| 14 | Chain of Responsibility | `OrderValidationChain` | Request, inventory, and fraud checks |
| 15 | State | `OrderState` | Enforces lifecycle transitions |
| 16 | Command | Reserve, Charge, and Refund commands | Encapsulates reversible operations |
| 17 | Observer | `OrderLifecycleListeners` | ERP, notification, analytics, and failure reactions |
| 18 | Mediator | `OrderWorkflowMediator` | Coordinates peer domains |
| 19 | Template Method | `AbstractCheckoutWorkflow` | Fixes checkout stage ordering |
| 20 | Iterator | `OrderTreeIterator` | Depth-first composite traversal |
| 21 | Visitor | `InventoryQuantityVisitor`, `FlattenedItemVisitor` | Quantity and response calculations |
| 22 | Memento | `OrderMemento` | Captures and restores order state |
| 23 | Interpreter | `PromoRuleInterpreter` | Evaluates promotional expressions |

## Repository Layout

| Path | Purpose |
|---|---|
| `docs/` | Phase 0 requirements, design, architecture, flow, and C4 documents |
| `docs/features/` | Feature reference documentation for order, inventory, and payment |
| `backend-service/` | Gradle wrapper, build, Java source, resources, and tests |
| `backend-service/src/main/java/com/company/orderplatform/order/` | Order feature and behavioral patterns |
| `backend-service/src/main/java/com/company/orderplatform/inventory/` | Inventory, Proxy, and Flyweight |
| `backend-service/src/main/java/com/company/orderplatform/payment/` | Payment, Decorator, and Adapter |
| `backend-service/src/test/java/` | Unit, web-slice, and integration tests |

## Prerequisites

- JDK 25
- No database, container, or cloud account

Verify:

```bash
java -version
./backend-service/gradlew --version
```

## Run

```bash
cd backend-service
./gradlew bootRun
```

The API listens on `http://localhost:8080`. Port collisions can be handled with:

```bash
SERVER_PORT=8081 ./gradlew bootRun
```

## Test

```bash
cd backend-service
./gradlew test
./gradlew check
```

The test suite covers a multi-item bundle checkout, idempotent replay, Bean Validation failure, payment
failure compensation, post-payment refund and inventory release, transient retry, state errors, and HTTP
status/error contracts.

## End-to-End Verification

```bash
curl -i -X POST http://localhost:8080/api/v1/orders \
  -H 'Content-Type: application/json' \
  -H 'X-Correlation-Id: demo-checkout' \
  -d '{
    "idempotencyKey": "demo-checkout-1",
    "customerReference": "customer-demo",
    "region": "US",
    "paymentToken": "token-approved",
    "customerTier": "VIP",
    "promotionExpression": "VIP AND SUBTOTAL_GE 100",
    "lines": [
      {"type":"ITEM","productId":"SKU-BOOK","quantity":2},
      {
        "type":"BUNDLE",
        "name":"Desk bundle",
        "children":[{"type":"ITEM","productId":"SKU-KEYBOARD","quantity":1}]
      }
    ]
  }'
```

Expected result:

- `201 Created`
- state `PAID`
- subtotal `128.98`
- discount `12.90`
- tax `9.29`
- total `125.37`
- a `Location` header containing the generated order ID

Use the returned ID:

```bash
curl -s http://localhost:8080/api/v1/orders/ORD_ID
curl -s http://localhost:8080/actuator/health
```

OpenAPI is available at `http://localhost:8080/swagger-ui.html`.

## Deterministic Failure Tokens

| Token | Behavior |
|---|---|
| `token-approved` | Successful payment |
| `token-declined` | `409 PAYMENT_FAILED`; reservation is released |
| `token-transient` | One deterministic retry, then success |
| `token-document-failure` | Payment succeeds, document fails, then refund/rollback |
| `token-fraud` | `400 ORDER_VALIDATION_FAILED` before side effects |

## Configuration

| Variable | Default | Purpose |
|---|---:|---|
| `SERVER_PORT` | `8080` | HTTP listener port |

## Data Reset

Orders, reservations, stock, and captured ERP payloads are in memory. Restart the backend to reset all
demonstration state. There is no migration or destructive local data command.

## External Dependencies

The legacy ERP, payment gateway, and notification channel are deterministic in-process adapters. Production
deployment would require authenticated provider adapters, durable storage, a transactional outbox, secret
management, and external observability without changing the domain contracts.

## Created File Summary

### Project and Phase 0

- `README.md`, `CHANGELOG.md`
- `docs/01-requirements.md`
- `docs/02-design-document.md`
- `docs/03-architecture-diagrams.md`
- `docs/04-data-flow-diagrams.md`
- `docs/05-c4-diagrams.md`
- `docs/features/order/README.md`
- `docs/features/inventory/README.md`
- `docs/features/payment/README.md`

### Build and runtime configuration

- `.gitignore`, `settings.gradle`, `build.gradle`, `gradle.properties`
- `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`,
  `gradle/wrapper/gradle-wrapper.properties`
- `config/checkstyle/checkstyle.xml`
- `src/main/resources/application.yml`

### Shared classes

- `OrderPlatformApplication`
- `common/CorrelationIdFilter`
- `common/ErrorResponse`
- `common/GlobalExceptionHandler`
- `common/InMemoryRepository`
- `common/SnowflakeIdGenerator`

### Inventory files

- DTO: `Reservation`
- Flyweight: `ProductSpec`, `ProductSpecFlyweightFactory`
- Proxy: `CachedCatalogProxy`
- Services: `CatalogService`, `InMemoryCatalogService`, `InventoryService`

### Order files

- Command: `OrderCommand`, `ReserveInventoryCommand`, `ChargePaymentCommand`, `RefundPaymentCommand`
- Controller: `OrderController`
- Domain: `Order`, `OrderBuilder`, `OrderBundle`, `OrderLineComponent`, `OrderLineItem`, `OrderMemento`,
  `OrderState`, `OrderTemplate`
- DTO: `OrderCheckoutRequest`, `OrderLineRequest`, `OrderItemResponse`, `OrderResponse`
- Event/Bridge: `NotificationChannel`, `OrderCheckoutFailedEvent`, `OrderLifecycleListeners`,
  `OrderNotification`, `OrderPaidEvent`, `PaidOrderNotification`, `WebhookNotificationChannel`
- Exception: `InvalidOrderStateException`, `OrderNotFoundException`, `OrderValidationException`
- Factory: `DocumentGeneratorFactory`, `GeneratedDocument`, `InvoiceDocumentFactory`,
  `PackingSlipDocumentFactory`, `OrderDocumentService`, `RegionalFulfillmentFactory`,
  `RegionalFulfillmentComponents`, `RegionalFulfillmentFactorySelector`, `TaxCalculator`,
  `UsFulfillmentFactory`, `EuFulfillmentFactory`
- Mapper/repository: `OrderMapper`, `InMemoryOrderRepository`
- Service: `AbstractCheckoutWorkflow`, `StandardCheckoutWorkflow`, `OrderAggregateFactory`,
  `OrderCheckoutFacade`, `OrderPricingService`, `OrderWorkflowMediator`
- Strategy/interpreter: `DiscountStrategy`, `PercentageDiscountStrategy`, `FixedAmountDiscountStrategy`,
  `DiscountStrategySelector`, `PromoRuleInterpreter`
- Validation: `OrderValidationHandler`, `RequestValidationHandler`, `InventoryValidationHandler`,
  `FraudPolicyValidationHandler`, `OrderValidationChain`
- Visitor/iterator: `OrderVisitor`, `OrderTreeIterator`, `FlattenedItemVisitor`, `InventoryQuantityVisitor`

The feature-level documentation for these files is in `docs/features/order/README.md`.

### Payment files

- Adapter: `LegacyErpClient`, `InMemoryLegacyErpClient`, `OrderErpPublisher`, `LegacyErpAdapter`
- Decorator: `PaymentProcessorDecorator`, `LoggingPaymentDecorator`, `RetryPaymentDecorator`,
  `AuditPaymentDecorator`, `PaymentProcessorConfiguration`
- DTO: `PaymentRequest`, `PaymentResult`
- Service: `PaymentProcessor`, `CorePaymentProcessor`, `PaymentFailedException`

The feature-level documentation for these files is in `docs/features/payment/README.md`.

### Tests

- `OrderCheckoutIntegrationTest`
- `OrderControllerWebTest`
- `OrderPatternTest`
- `OrderStateTest`

## Known Gaps

- No authentication, authorization, tenant isolation, or durable persistence
- No real payment, ERP, email, SMS, webhook, or broker integration
- Local event observers are synchronous
- Inventory and orders reset on restart

See [Phase 0 documentation](docs/01-requirements.md) for requirements and production parity decisions.

