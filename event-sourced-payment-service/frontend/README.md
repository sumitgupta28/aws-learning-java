# Payment Event Visualizer

React, TypeScript, Vite, and Tailwind dashboard for payment commands, raw event inspection, aggregate time travel,
outbox delivery, settlement totals, and projection rebuilds.

Run from this directory:

```bash
npm install
npm test
npm run build
npm run dev
```

The Vite development server uses port `5173` and proxies `/api` to backend port `8080`. Set `VITE_API_URL` when the
frontend is hosted separately from the API.

