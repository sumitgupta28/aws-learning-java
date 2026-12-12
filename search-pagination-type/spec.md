# Role & Objective
Act as a Principal Full-Stack Software Architect. Design and generate a complete, production-grade reference application demonstrating all **five core types of REST API pagination** (**Offset-based**, **Page-based**, **Cursor-based**, **Keyset/Seek**, and **Time-based**) with dedicated search/filter capabilities and an interactive UI to benchmark, inspect, and compare them side-by-side.

---

# Tech Stack & Project Constraints

## Backend
- **Language & Framework:** Java 21+, Spring Boot 3.4+
- **Build Tool:** **Gradle with Groovy DSL** (`build.gradle`, `settings.gradle`) — do not use Kotlin DSL or Maven.
- **Database:** **PostgreSQL** (no H2/in-memory databases) with **Spring Data JPA** and **Flyway** database migrations (`src/main/resources/db/migration`).
- **Observability / Query Inspection:** Include Hibernate/Spring Boot SQL logging and an endpoint or response metadata field showing executed SQL query patterns, execution time (`executionTimeMs`), and PostgreSQL `EXPLAIN ANALYZE` plan summaries so users can visually see deep-offset scan penalties vs. index seeks.
- **Standardized Package Structure:** Strictly organize Java code under `com.example.paginationlab` using these exact packages:
    - `controller`
    - `service`
    - `dto`
    - `repository`
    - `model`
    - `exceptions`

## Frontend
- **Framework & Styling:** **React 19+** (Vite + TypeScript) styled with **Tailwind CSS**.
- **UI Architecture:** Clean, developer-focused dashboard with tabs or split views for each pagination strategy, live query parameter inspection, HTTP request/response JSON viewer, and latency/performance metrics.

## Infrastructure & Local Execution
- Provide a `docker-compose.yml` running PostgreSQL 16+ and a `README.md` with exact startup instructions.

---

# Domain Model & Database Schema (Flyway)
Create a realistic domain entity **`AuditEvent` / `OrderTransaction`** (choose one rich dataset, e.g., `order_transactions` with ~100,000 seeded rows via a Flyway migration or deterministic SQL `generate_series` script) so deep-pagination performance differences are measurable:
- `id` (`BIGSERIAL PRIMARY KEY` — sequential numeric key for Keyset/Seek)
- `public_id` (`UUID UNIQUE NOT NULL` — used inside Base64-encoded opaque cursors)
- `customer_email` (`VARCHAR(255) NOT NULL` — indexed for search)
- `category` (`VARCHAR(50) NOT NULL` — e.g., `ELECTRONICS`, `BOOKS`, `CLOUD`, `GROCERY` for filtering)
- `status` (`VARCHAR(30) NOT NULL` — e.g., `COMPLETED`, `PENDING`, `FAILED`)
- `amount` (`NUMERIC(10, 2) NOT NULL`)
- `created_at` (`TIMESTAMPTZ NOT NULL` — indexed with `(created_at DESC, id DESC)` tie-breaker for Time-based pagination)

Include explicit Flyway migrations (`V1__create_schema.sql`, `V2__create_indexes.sql`, `V3__seed_data.sql`) creating composite B-Tree indexes tailored for Keyset (`(id ASC)`), Cursor (`(created_at DESC, id DESC)`), and Time-based (`(created_at DESC, id DESC)`) queries.

---

# Backend API Specifications (All 5 Pagination Strategies)
Implement five distinct REST endpoints under `/api/v1/transactions/...`. Every endpoint must support search/filtering (`search` by customer email/keyword, `category`, `status`) and return a standardized envelope containing `data`, `pagination` metadata, and `diagnostics` (`executionTimeMs`, `queryStrategy`, `generatedSqlHint`).

1. **Offset-based Pagination (`GET /api/v1/transactions/offset`)**
    - **Params:** `offset` (default `0`), `limit` (default `20`), `search`, `category`, `status`, `sortBy`, `sortDir`
    - **Behavior:** Translates directly to SQL `LIMIT :limit OFFSET :offset`.
    - **Metadata:** `offset`, `limit`, `totalElements`, `hasNext`, `hasPrevious`.

2. **Page-based Pagination (`GET /api/v1/transactions/page`)**
    - **Params:** `page` (1-indexed for UI ergonomics, converted to 0-indexed internally), `pageSize` (default `20`), `search`, `category`, `status`, `sortBy`, `sortDir`
    - **Behavior:** Uses Spring Data `Pageable` / `Page<T>` with `COUNT(*)` query.
    - **Metadata:** `currentPage`, `pageSize`, `totalPages`, `totalElements`, `isFirst`, `isLast`.

3. **Cursor-based Pagination (`GET /api/v1/transactions/cursor`)**
    - **Params:** `cursor` (optional Base64URL-encoded JSON token containing `{ "createdAt": "...", "id": 123, "direction": "NEXT|PREV" }`), `limit` (default `20`), `direction` (`NEXT` or `PREV`), `search`, `category`, `status`
    - **Behavior:** Decodes opaque cursor, validates integrity (throw custom `InvalidCursorException` handled by `@RestControllerAdvice` returning HTTP `400`), fetches `limit + 1` rows using tuple comparison `(created_at, id) < (:createdAt, :id)` to determine `hasNext`/`hasPrevious` **without running `COUNT(*)`**.
    - **Metadata:** `nextCursor`, `prevCursor`, `hasNext`, `hasPrevious`, `limit`.

4. **Keyset (Seek) Pagination (`GET /api/v1/transactions/keyset`)**
    - **Params:** `sinceId` (default `0` for forward seek) or `beforeId`, `limit` (default `20`), `search`, `category`, `status`
    - **Behavior:** Deterministic index seek (`WHERE id > :sinceId ORDER BY id ASC LIMIT :limit + 1`) without `OFFSET` or `COUNT(*)`.
    - **Metadata:** `lastSeenId`, `firstSeenId`, `hasMore`, `limit`.

5. **Time-based Pagination (`GET /api/v1/transactions/time`)**
    - **Params:** `startTime` (ISO-8601 `Instant`), `endTime` (ISO-8601 `Instant`), `tieBreakerId` (optional `Long` to prevent duplicate/missed records when timestamps collide), `limit` (default `20`), `search`, `category`, `status`
    - **Behavior:** Slices chronological windows (`created_at BETWEEN :startTime AND :endTime` with composite tie-breaker `(created_at, id) < (:cursorTime, :tieBreakerId)`).
    - **Metadata:** `windowStart`, `windowEnd`, `nextBeforeTimestamp`, `nextTieBreakerId`, `hasMore`.

---

# Frontend UI Specifications (React + Tailwind CSS)
Build a responsive, clean developer workbench UI with the following layout and interactive screens:

1. **Top Navigation & Strategy Switcher:**
    - 5 dedicated tabs: **Offset**, **Page**, **Cursor**, **Keyset (Seek)**, and **Time-based**, plus a **6th "Benchmark & Compare" view**.
2. **Global Search & Filter Bar (Shared across all tabs):**
    - Search input (`customer_email`), dropdowns for `Category` and `Status`, `Page/Limit Size` selector (`10`, `20`, `50`, `100`), and a **"Simulate Live Insert" button** (calls `POST /api/v1/transactions/simulate-insert`) so the user can test row-shifting/duplicate anomalies in Offset/Page mode vs. stability in Cursor/Keyset mode.
3. **Strategy-Specific Navigation Controls (Tailored per tab):**
    - **Offset Tab:** Numeric `Offset` jump input (with quick presets: `0`, `1,000`, `50,000`, `90,000` to demonstrate deep-offset latency degradation), `Prev / Next` step buttons.
    - **Page Tab:** Classic numbered pagination bar (`1, 2, 3 ... 5000`), `First / Last` buttons, and `Page Size` dropdown.
    - **Cursor Tab:** `Previous Page` & `Next Page` buttons (no page numbers), plus a live **Decoded Cursor Inspector** badge showing the raw Base64 token and its decoded JSON payload.
    - **Keyset Tab:** `Load After ID #X` seek button, jump-to-ID input (`since_id`), and monotonic ID range indicator (`Showing IDs 501 – 520`).
    - **Time-based Tab:** Quick relative time presets (`Last 15m`, `Last 1h`, `Last 24h`, `Last 7d`), ISO-8601 `Start Time` / `End Time` pickers, and `Load Older Events` button.
4. **Live Diagnostics & API Inspector Drawer/Panel:**
    - Displays the exact `GET` URL with query parameters, backend execution time (`ms`), row count vs. `COUNT(*)` overhead indicator, and collapsible raw JSON response payload.

---

# Deliverables
Generate the complete codebase cleanly organized by file path:
1. `docker-compose.yml`
2. Backend `build.gradle`, `settings.gradle`, `application.yml`, and Flyway SQL scripts (`V1`, `V2`, `V3`)
3. Complete Java backend implementation across `model`, `dto`, `repository`, `service`, `controller`, and `exceptions`
4. Complete React + Tailwind frontend (`package.json`, `tailwind.config.js`, API client, reusable table/diagnostics components, and all 5 pagination view components)