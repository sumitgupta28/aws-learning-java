# Spring Boot WebSocket Order Tracking

A React and Spring Boot demo for live order and delivery tracking using STOMP over SockJS.

## Decision: problem / alternatives / chosen approach

- **Problem:** Clients need delivery progress as it changes; repeated polling adds latency and unnecessary traffic.
- **Alternatives:** Short-interval HTTP polling or server-sent events for one-way updates.
- **Chosen approach:** Use REST for order commands and STOMP over WebSocket/SockJS for broker-managed broadcasts to
  both global and order-specific topics.

## Architecture

```mermaid
sequenceDiagram
    participant UI as React UI
    participant REST as OrderController
    participant Service as OrderTrackingService
    participant WS as STOMP Broker

    UI->>REST: POST /api/orders
    REST->>Service: create order
    Service->>WS: Broadcast /topic/orders and /topic/orders/{id}
    WS-->>UI: Live order update
    loop Every 3 seconds
        Service->>Service: Advance delivery progress
        Service->>WS: Broadcast location/status
        WS-->>UI: Live position update
    end
```

## Features

- Create and list delivery orders with REST APIs
- Broadcast order updates to `/topic/orders`
- Subscribe to one order at `/topic/orders/{orderId}`
- Simulate courier movement every three seconds
- Update or cancel an order from the React UI

## Run

Start the backend:

```bash
cd spring-boot-websocket
./gradlew bootRun
```

Start the React frontend in another terminal:

```bash
cd spring-boot-websocket/frontend
npm install
npm run dev -- --host 0.0.0.0 --port 5178
```

Open http://localhost:5178.

Swagger UI is available at http://localhost:8096/swagger-ui/index.html and the OpenAPI document is at
http://localhost:8096/v3/api-docs.

## REST examples

Create an order:

```bash
curl -i -X POST http://localhost:8096/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"customerName":"Jordan Lee","destination":"Mission District, San Francisco"}'
```

List orders:

```bash
curl -i http://localhost:8096/api/orders
```

Get an order (replace `{id}`):

```bash
curl -i http://localhost:8096/api/orders/{id}
```

Mark an order delivered:

```bash
curl -i -X PUT http://localhost:8096/api/orders/{id}/status \
  -H 'Content-Type: application/json' \
  -d '{"status":"DELIVERED"}'
```

Supported statuses:

- `PREPARING`
- `IN_TRANSIT`
- `DELIVERED`
- `CANCELLED`

## WebSocket

The SockJS/STOMP endpoint is:

```text
http://localhost:8096/ws
```

Global order updates:

```text
/topic/orders
```

One-order updates:

```text
/topic/orders/{orderId}
```

## Build and test

```bash
cd spring-boot-websocket
./gradlew test
./gradlew bootJar

cd frontend
npm run build
```
