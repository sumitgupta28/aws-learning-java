# CQRS Payments Frontend

React + TypeScript + Vite + Tailwind UI for the CQRS payment service.

## Routes

| Route | Purpose |
|---|---|
| `/transactions` | Authorize, capture, refund, or cancel a payment |
| `/payments` | Inspect one payment or page through merchant projections |

## Development

Run PostgreSQL and the backend first, then execute from this directory:

```bash
npm install
npm run dev
```

Open <http://localhost:5181>. Vite proxies `/api` requests to `http://localhost:8080`.

## Verify

```bash
npm run build
npm test
```

The build performs TypeScript strict checking and Vite production bundling. The test suite verifies that both
required route surfaces render.
