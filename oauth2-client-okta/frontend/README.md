# Order Frontend

## Decision

| Problem | Alternative | Chosen approach |
|---|---|---|
| Authenticated browser requests without token access | Store tokens in local/session storage | Credentialed BFF fetches with CSRF cookie/header validation |

```mermaid
flowchart LR
    App --> SessionHook["Session hook"]
    App --> OrdersHook["Orders hook"]
    SessionHook --> Api["apiFetch"]
    OrdersHook --> Api
    Api -->|"credentials + XSRF"| Bff
```

The UI includes signed-out, loading, empty, error, create-success, and authenticated profile states.

```bash
cp .env.example .env.local
npm install
npm run dev
```

Verification:

```bash
npm run lint
npm test
VITE_BFF_URL=http://localhost:8080 npm run build
```
