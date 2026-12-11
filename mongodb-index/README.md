# mongodb-index — QuickBite

Food delivery demo showing five MongoDB index types with Spring Data MongoDB.
Backend `quickbite-backend` (Spring Boot 3.5, Java 21, port 8100), UI `quickbite-frontend` (React + Tailwind, port 5180),
MongoDB on host port 27018.

## Decision: problem / alternatives / chosen approach

- **Problem:** Common food-delivery queries need correctness and speed across equality, sorting, geospatial, and expiry
  access patterns.
- **Alternatives:** Scan complete collections, keep separate materialized query collections, or index every field.
- **Chosen approach:** Assign one purpose-built MongoDB index per access pattern—unique, 2dsphere, multikey/sort,
  compound ESR, and TTL—and expose live index metadata for inspection.

```bash
cd quickbite-backend && docker compose up -d && ./gradlew bootRun    # Gradle wrapper needs JDK 21
cd quickbite-frontend && npm install && npm run dev                   # http://localhost:5180
```

Swagger UI: http://localhost:8100/swagger-ui.html. The seeder fills empty collections on startup
(users `alice@example.com` = `user_123`, `bob@example.com` = `user_456`, 8 restaurants around Allen, TX, 5 orders).

## Indexes

| Collection | Index | Type | Used by |
|---|---|---|---|
| `users` | `email` | unique | register / login |
| `restaurants` | `location` | 2dsphere | `GET /api/restaurants/nearby` (`$near`) |
| `restaurants` | `tags_rating_idx {tags:1, rating:-1}` | multikey + sort | tag filter |
| `orders` | `user_status_date_idx {userId:1, status:1, orderedAt:-1}` | compound, ESR | `GET /api/orders?userId=&status=` |
| `loginCodes` | `createdAt` | TTL, 300 s | OTP codes auto-expire |

ESR: **E**quality (`userId`, `status`) → **S**ort (`orderedAt` desc), so the query is answered from the index without an
in-memory sort. Indexes are created at startup via `spring.data.mongodb.auto-index-creation=true`.
`GET /api/debug/indexes` returns the live metadata (also shown in the UI's *Auth & Indexes* tab).

Note: MongoDB's TTL monitor runs about once a minute, so a code can outlive 5 minutes slightly in the database;
`AuthService` therefore also checks the age on verification.

## Endpoints

`POST /api/users/register`, `POST /api/users/login`, `GET /api/restaurants`, `GET /api/restaurants/nearby`,
`POST /api/orders`, `GET /api/orders`, `POST /api/auth/send-code`, `POST /api/auth/verify-code`, `GET /api/debug/indexes`.

```mermaid
flowchart LR
  UI[React UI] --> C[Controllers] --> S[Services] --> R[Repositories] --> M[(MongoDB)]
```
