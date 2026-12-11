# Consistent hashing dashboard

React 19 + TypeScript + Vite frontend for the [consistent-hashing demo](../README.md). It turns the backend's routing and migration APIs into a visible learning console instead of requiring operators to compose every curl request manually.

```mermaid
flowchart LR
    Operator[Operator] --> UI[React dashboard :5173]
    UI -->|topology and profile APIs| API[Spring Boot :8080]
    API --> DB[(PostgreSQL shards)]
    API --> Redis[(Redis)]
```

## Purpose and decision

The UI polls cluster topology and provides migration controls, a profile tester, request simulator, and routing audit terminal. React state and one-second polling keep the demo easy to inspect; WebSockets or server-sent events would reduce latency but add transport complexity that is not central to consistent-hashing decisions. See the [parent module README](../README.md) for the full architecture and migration workflow.

The stack is Vite, React, TypeScript, Tailwind CSS, Axios, Lucide React, and Oxlint. The dev server listens on port 5173 and calls `http://localhost:8080`; set `VITE_API_URL` to override it.

```bash
npm install
npm run dev
npm run lint
npm run build
```
