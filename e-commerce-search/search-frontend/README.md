# Search frontend

React 19 + TypeScript + Vite UI for the [e-commerce search demo](../README.md). It exercises PostgreSQL-backed product relevance and filter queries through a compact catalog interface rather than duplicating search logic in the browser.

```mermaid
flowchart LR
    Shopper --> UI[React search UI :5179]
    UI -->|Axios search request| API[Spring Boot :8099]
    API --> PG[(PostgreSQL full-text indexes)]
```

## Purpose and decision

The frontend maps query, category, price, tags, color, attributes, and sort controls to the backend API. Server-side PostgreSQL search is chosen so B-tree, GIN, and full-text behavior remain observable; loading all products and filtering client-side would conceal the indexing lesson and scale poorly. Tailwind CSS provides the demo UI, Axios handles HTTP, and Oxlint checks TypeScript sources.

```bash
npm install
npm run dev     # http://localhost:5179
npm run lint
npm run build
```

The backend defaults to `http://localhost:8099`; set `VITE_API_URL` to override it. See the [parent module README](../README.md) for PostgreSQL startup, API parameters, and index details.
