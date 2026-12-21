# Types of Pagination in REST API

The primary types of REST API pagination are **Offset-based, Page-based, Cursor-based, Keyset (Seek), and Time-based pagination**. Each method splits large datasets into smaller chunks differently, trading off implementation simplicity against database performance and data consistency.

## Core Pagination Methods

* **Offset-based Pagination:** 
    - Clients pass an `offset` (how many records to skip) and a `limit` (how many records to return), such as `GET /items?offset=40&limit=20`. 
    - It maps directly to SQL `LIMIT` and `OFFSET` clauses, making it simple to build, though performance degrades on deep pages because the database still scans skipped rows.
---
* **Page-based Pagination:** 
    - A variation of offset pagination where clients request a specific page number and `pageSize` (or `size`), such as `GET /items?page=3&pageSize=20`. 
    - It works well for traditional UIs with numbered page links, but suffers from the same deep-offset performance drop and can show duplicate or skipped items if records are inserted or deleted while browsing.
---
* **Cursor-based Pagination:** 
    - The server returns an opaque, encoded pointer (`cursor` or `nextPageToken`) referencing a specific record, which the client sends back in the next request (e.g., `GET /items?after=xyz123&limit=20`). 
    - It scales efficiently on massive, real-time datasets and prevents missed or duplicate items during live updates, though users cannot jump directly to an arbitrary page number.
---
* **Keyset (Seek) Pagination:** 
    - Clients filter results using a sequential, indexed field from the last seen record—such as an auto-incrementing ID—via parameters like `since_id` (e.g., `GET /items?since_id=500&limit=20`). 
    - It delivers fast, consistent `WHERE`-clause lookups without the overhead of encoding opaque cursors, but tightly couples pagination to a strict sort order.
---
* **Time-based Pagination:** 
    - A specialized form of keyset pagination that slices data using timestamps or date ranges (e.g., `GET /logs?start_time=2026-01-01T00:00:00Z&limit=50`). 
    - It is ideal for chronological feeds, event logs, and analytics, provided every record has a reliable, unique timestamp.
---

## Comparison of Approaches

| Pagination method | Postgres SQL query (example) | Business use case | Pros | Cons |
| :--- | :--- | :--- | :--- | :--- |
| **Offset-based** | `SELECT id, name, created_at FROM items ORDER BY created_at DESC, id DESC LIMIT 20 OFFSET 400;` | Simple admin lists, small/medium datasets | Very easy to implement; supports arbitrary page jumps | Slow on deep pages; can show duplicates/misses if data changes between requests |
| **Page-based** | `SELECT id, name, created_at FROM items ORDER BY created_at DESC, id DESC LIMIT 20 OFFSET (3 - 1) * 20;` | Traditional UIs with page numbers (1,2,3...) | Familiar UX; straightforward API contract | Same deep-offset cost as offset pagination; unstable under concurrent inserts/deletes |
| **Cursor-based** | `SELECT id, name, created_at FROM items WHERE (created_at, id) < ('2026-12-11 20:10:00+00', 98765) ORDER BY created_at DESC, id DESC LIMIT 20;` | Social feeds, timelines, high-write systems | Fast and stable for large datasets; avoids duplicate/skip issues | No direct jump to page N; cursor encoding/decoding adds complexity |
| **Keyset (Seek)** | `SELECT id, name, created_at FROM items WHERE id > 5000 ORDER BY id ASC LIMIT 20;` | Infinite scroll on monotonic keys (`id`, sequence) | Very performant with index; deterministic traversal | Requires strict indexed sort key; limited flexible sorting/filtering |
| **Time-based** | `SELECT id, event_type, occurred_at FROM events WHERE occurred_at >= '2026-01-01T00:00:00Z' AND occurred_at < '2026-01-01T01:00:00Z' ORDER BY occurred_at ASC, id ASC LIMIT 50;` | Logs, audit trails, analytics/event windows | Natural for chronological data; good partition/index alignment | Needs reliable timestamps (and tie-breaker like `id`); uneven time buckets can produce variable page sizes |

## Recommended UI addition

Add a **GraphQL Explorer** tab after the REST pagination strategy tabs and before **Benchmark & Compare**. The tab should
provide:

1. A pagination strategy selector for **Cursor**, **Keyset**, or **Offset**.
2. The shared customer search, category, status, row-limit, and live-insert controls.
3. Additional filters for multiple categories/statuses, amount ranges, and time ranges.
4. Transaction field checkboxes plus optional diagnostics and `totalCount` selection.
5. Editable GraphQL query and variables panels with a **Run query** action.
6. A result table based on the fields requested by the client.
7. Diagnostics for selected SQL columns, resolver/database time, `COUNT(*)` usage, generated SQL, and `EXPLAIN ANALYZE`.
8. Collapsible raw response, GraphQL errors, and HTTP request payload sections.

This UI should make GraphQL-specific benefits visible: typed inputs, client-selected fields, reusable fragments, connection
pagination, and schema-driven validation. See [graphql.md](./graphql.md) for the proposed schema, query examples, and
implementation phases.
