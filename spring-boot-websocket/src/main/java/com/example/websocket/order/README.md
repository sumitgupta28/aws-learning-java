# Order Tracking Feature

This package contains the order creation, status update, scheduled delivery simulation, REST controller, DTO, and domain model for live tracking.

```mermaid
flowchart LR
    UI[React Tracking UI] -->|POST / PUT / GET| REST[OrderController]
    REST --> Service[OrderTrackingService]
    Service --> Store[(In-memory order store)]
    Service -->|STOMP broadcasts| Broker[/Simple Broker /topic/]
    Broker -->|/topic/orders| UI
    Broker -->|/topic/orders/{id}| UI
    Scheduler[Scheduled simulator] -->|Every 3 seconds| Service
```

## Package structure

- `controller` – REST endpoints only
- `service` – order business logic and WebSocket broadcasts
- `domain` – delivery order and status model
- `dto` – immutable API request/response records
