# Login Frontend

React 19 and TypeScript SPA for Phase 1 registration, login, logout, silent access-token refresh, and the protected profile dashboard. Access tokens remain in memory; refresh tokens are handled only as credentialed HTTP-only cookies by the backend. A country preference is stored separately in local storage.

## Decision: problem / alternatives / chosen approach

- **Problem:** Keep the UI authenticated without exposing long-lived credentials to JavaScript.
- **Alternatives:** Persist access tokens in local storage, keep a server-side session, or skip automatic refresh.
- **Chosen approach:** Store short-lived access tokens in memory and let an Axios interceptor retry one failed protected request after rotating the HTTP-only refresh cookie.
- **Country routing:** Register and login use ISO 3166-1 alpha-2 `regionCode` values. The selected country is shared across both forms and persists under the `login.countryCode` local-storage key. Refresh and logout send it as `X-Region-Code`. Authentication tokens are never persisted in local storage.

```mermaid
sequenceDiagram
    participant UI as React SPA
    participant API as Auth API
    UI->>API: POST /auth/login with email, password, regionCode
    API-->>UI: access token + HTTP-only refresh cookie
    UI->>API: GET /users/me with Bearer token
    alt Access token expired
        UI->>API: POST /auth/refresh with cookie + X-Region-Code
        API-->>UI: replacement access token + rotated cookie
        UI->>API: Retry GET /users/me
    end
```

## Run

```bash
npm install
npm run dev -- --host 0.0.0.0 --port 5179
```

The default backend origin is `http://localhost:8099`. Override it with `VITE_API_BASE_URL` in `.env.local`.

## Validate

```bash
npm run build
npm test
```

Vitest covers form validation, country persistence and selection, request region routing, authentication state, route protection, dashboard behavior, token storage, and refresh retry handling.
