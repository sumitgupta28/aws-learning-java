# QuickBite frontend

React 19 + TypeScript + Vite UI for the [MongoDB index learning demo](../README.md). It exposes registration, restaurant discovery, orders, OTP codes, and live index metadata so each index type can be tied to a user operation.

```mermaid
flowchart LR
    Customer --> UI[QuickBite UI :5180]
    UI -->|Axios| API[Spring Boot :8100]
    API --> Mongo[(MongoDB :27018)]
    Mongo -->|index metadata| UI
```

## Purpose and decision

The browser delegates query work to the Spring backend and displays the returned behavior and `/api/debug/indexes` metadata. Alternative: implementing a local data store would avoid MongoDB requirements but would invalidate the demo's goal of observing unique, geospatial, multikey, compound ESR, and TTL indexes. The stack is React, TypeScript, Vite, Tailwind CSS, Axios, Lucide React, and Oxlint.

```bash
npm install
npm run dev     # http://localhost:5180
npm run lint
npm run build
```

The API defaults to `http://localhost:8100`; set `VITE_API_URL` to override it. See the [parent module README](../README.md) for backend, MongoDB, seeded data, and endpoint setup.
