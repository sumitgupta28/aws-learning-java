# Order tracking frontend

React 19 + TypeScript + Vite UI for the [Spring Boot WebSocket order demo](../README.md). It provides a browser view of REST-created orders and courier updates delivered over STOMP/SockJS.

```mermaid
flowchart LR
    UI[React UI :5178] -->|REST order commands| API[Spring Boot :8096]
    API -->|STOMP /topic/orders| UI
    UI <-->|SockJS /ws| Broker[STOMP broker]
```

## Purpose and decision

The frontend uses REST for create/list/status commands and STOMP subscriptions for live state, avoiding refresh polling. Native WebSockets could carry custom messages with less framing, but STOMP gives the demo stable topic and per-order destination semantics. The stack is React, TypeScript, Vite, `@stomp/stompjs`, and `sockjs-client`; backend and WebSocket defaults are `http://localhost:8096`.

```bash
npm install
npm run dev -- --host 0.0.0.0 --port 5178
npm run lint
npm run build
```

Open http://localhost:5178. See the [parent module README](../README.md) for backend setup and the order API contract.
