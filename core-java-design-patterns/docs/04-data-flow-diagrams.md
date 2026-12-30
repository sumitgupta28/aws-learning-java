# Order Processing Data-Flow Diagrams

## Primary Checkout Write Flow

```mermaid
sequenceDiagram
    actor Client
    participant Controller as OrderController
    participant Facade as OrderCheckoutFacade
    participant Workflow as StandardCheckoutWorkflow
    participant Chain as ValidationChain
    participant Mediator as OrderWorkflowMediator
    participant Inventory as InventoryService
    participant Payment as DecoratedPaymentProcessor
    participant Store as OrderStore
    participant Events as EventPublisher

    Client->>Controller: POST /api/v1/orders
    Controller->>Facade: checkout(request)
    Facade->>Store: findByIdempotencyKey
    alt existing order
        Store-->>Facade: prior order
        Facade-->>Controller: replay response
    else new checkout
        Facade->>Workflow: execute(request)
        Workflow->>Chain: validate(request)
        Chain-->>Workflow: validation result
        Workflow->>Mediator: orchestrate(context)
        Mediator->>Store: save PENDING snapshot
        Mediator->>Inventory: reserve command
        Inventory-->>Mediator: reservation
        Mediator->>Payment: charge command
        Payment-->>Mediator: payment result
        Mediator->>Store: transition to PAID
        Mediator->>Events: publish OrderPaid
        Events-->>Mediator: observers complete
        Mediator-->>Workflow: checkout result
        Workflow-->>Facade: immutable response
        Facade-->>Controller: 201 Created
    end
```

## Payment Failure and Compensation

```mermaid
sequenceDiagram
    participant Mediator as OrderWorkflowMediator
    participant Memento as OrderMemento
    participant Reserve as ReserveInventoryCommand
    participant Charge as ChargePaymentCommand
    participant Store as OrderStore
    participant Events as EventPublisher

    Mediator->>Memento: capture order
    Mediator->>Reserve: execute
    Reserve-->>Mediator: reservation successful
    Mediator->>Charge: execute
    Charge-->>Mediator: rejected
    Mediator->>Reserve: undo
    Mediator->>Store: restore memento
    Mediator->>Events: publish OrderCheckoutFailed
    Mediator-->>Mediator: throw PaymentFailedException
```

## Post-Payment Failure and Refund

```mermaid
flowchart TD
    C["Successful payment"] --> D{"Document generation succeeds?"}
    D -->|Yes| S["Commit PAID state"]
    D -->|No| R["Undo charge via refund command"]
    R --> I["Undo inventory reservation"]
    I --> M["Restore order memento"]
    M --> E["Publish failed checkout event"]
    E --> F["Return 409 Conflict"]
```

## Order Read Flow

```mermaid
sequenceDiagram
    actor Client
    participant Controller as OrderController
    participant Facade as OrderCheckoutFacade
    participant Service as OrderQueryService
    participant Store as OrderStore
    participant Mapper as OrderMapper

    Client->>Controller: GET /api/v1/orders/{id}
    Controller->>Facade: findById(id)
    Facade->>Service: findById(id)
    Service->>Store: get(id)
    alt found
        Store-->>Service: Order
        Service->>Mapper: toResponse(Order)
        Mapper-->>Service: OrderResponse
        Service-->>Facade: Optional response
    else missing
        Store-->>Service: empty
        Service-->>Facade: empty
        Facade-->>Controller: OrderNotFoundException
    end
    Controller-->>Client: 200 or 404
```

## Catalog Proxy Cache Flow

```mermaid
flowchart TD
    Q["Catalog product lookup"] --> P{"Guarded by proxy?"}
    P -->|No| X["Reject invalid identifier"]
    P -->|Yes| H{"Valid cache hit?"}
    H -->|Yes| R["Return cached ProductSpec"]
    H -->|No| S["Read canonical catalog service"]
    S --> O{"Product exists?"}
    O -->|No| N["Return product-not-found result"]
    O -->|Yes| F["Intern canonical flyweight"]
    F --> C["Cache ProductSpec"]
    C --> R
```

## Composite Traversal and Visitor Flow

```mermaid
flowchart LR
    Root["OrderBundle root"] --> Iterator["Depth-first iterator"]
    Iterator --> Leaf1["Item leaf"]
    Iterator --> Bundle["Nested bundle"]
    Bundle --> Leaf2["Item leaf"]
    Leaf1 --> Visitor["Summary / Tax visitor"]
    Leaf2 --> Visitor
    Bundle --> Visitor
    Visitor --> Result["Totals and export model"]
```

The iterator owns traversal mechanics. Visitor implementations own calculations and export transformations;
order-line classes do not acquire unrelated tax or serialization behavior.

## Observer and Background-Style Flow

```mermaid
flowchart TB
    E["Order lifecycle event"] --> P["Spring event publisher"]
    P --> I["Inventory event listener"]
    P --> A["Analytics event listener"]
    P --> N["Notification event listener"]
    I --> IM["Reservation audit metric"]
    A --> AM["Checkout counters"]
    N --> B["Bridge abstraction"]
    B --> CH["Selected output channel"]
```

Local listeners execute synchronously and deterministically. A future broker should receive the same event
contract through a transactional outbox, with duplicate-safe consumers.

## Error Handling and Retry Flow

```mermaid
flowchart TD
    OP["Payment operation"] --> T{"Transient failure?"}
    T -->|Yes| A{"Attempts remaining?"}
    A -->|Yes| W["Bounded backoff"]
    W --> OP
    A -->|No| P["PaymentFailedException"]
    T -->|No| P
    P --> U["Execute successful command undos"]
    U --> Z["Restore memento"]
    Z --> H["Global exception handler"]
    H --> E["Standard ErrorResponse"]
```

Retries are limited to payment-specific transient failures, have a maximum attempt count, and always remain
under one checkout operation and idempotency key.

## State Transition Flow

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> PAID: successful charge
    PENDING --> CANCELLED: cancel
    PAID --> SHIPPED: fulfill
    PAID --> CANCELLED: compensation/refund
    SHIPPED --> [*]
    CANCELLED --> [*]
    SHIPPED --> SHIPPED: reject transition
    CANCELLED --> PAID: reject transition
```

