# Order tracking feature

This package owns order commands, delivery simulation, immutable DTOs, and live broadcasts for the [Spring Boot WebSocket parent module](../../../../../../../README.md). It keeps the tracking demo focused on one aggregate while the root module supplies transport and application wiring.

```mermaid
flowchart LR
    UI[React UI] -->|POST PUT GET| REST[OrderController]
    REST --> Service[OrderTrackingService]
    Service --> Store[(In-memory store)]
    Scheduler[3-second simulator] --> Service
    Service -->|STOMP| Broker[/topic/orders/]
    Broker --> UI
```

## Decision

REST handles commands and initial reads, while the embedded STOMP broker broadcasts global and per-order changes. This separates command semantics from push delivery; returning every update only through long polling would be simpler but would obscure the WebSocket purpose. Alternative: a durable datastore would be appropriate for production, but is deliberately outside this narrow transport demo.

- `controller` – REST endpoints only
- `service` – order logic, simulation, and broadcasts
- `domain` – delivery order and status model
- `dto` – immutable API records
