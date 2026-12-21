# Phase 4 Document Frontend

React 19, Vite, and Tailwind dashboard for the Phase 2 API and Phase 3 processing pipeline. The browser validates a
file, requests a short-lived presigned S3 PUT URL, uploads bytes directly to S3, and polls DynamoDB-backed API status
until processing completes.

## Decision: problem / alternatives / chosen approach

- **Problem:** Users need a responsive upload and processing dashboard without proxying file bytes through Spring Boot.
- **Alternatives:** Multipart upload to the backend, manually refresh status, or expose raw S3/DynamoDB access to the
  browser.
- **Chosen approach:** The UI controls only JSON metadata through the backend API, reports direct S3 upload progress,
  and receives temporary detail/download URLs from the backend.

```mermaid
flowchart LR
    Browser[React dashboard] -->|POST file metadata| API[Spring Boot]
    API -->|Presigned PUT + pending record| Browser
    Browser -->|PUT file with progress| S3[(Ingest S3)]
    S3 --> Lambda[Processor Lambda]
    Browser -->|Poll every 3 seconds| API
    API --> DDB[(DynamoDB)]
    API -->|Presigned GET| Browser
```

## Features

- Drag-and-drop and file-picker upload.
- Client validation for PNG, JPEG, PDF, empty files, and the 25 MB limit.
- Direct-to-S3 progress reporting with `XMLHttpRequest`.
- Automatic polling only while documents are `PENDING` or `PROCESSING`.
- Status counts, metadata summary, processing failure messages, image thumbnails, and temporary downloads.
- Confirmation-based hard deletion and RFC 7807-friendly errors.
- Polling toggle and responsive dark dashboard.

## Prerequisites

Node 20+, the Phase 2 backend on port `8099`, and Phase 1/3 AWS-compatible infrastructure for end-to-end processing.
The backend CORS configuration must allow the frontend origin `http://localhost:5179`.

## Run

From `event-driven-document-processing/`:

```bash
make phase4-install
make phase4-run
```

Open <http://localhost:5179>. Vite proxies `/api` to `http://localhost:8099`. For a separate deployed API:

```bash
cd frontend
VITE_API_BASE_URL=https://api.example.com npm run build
```

The variable may include or omit `/api`; the client normalizes it.

## Verification

```bash
make phase4-test
make phase4-build
```

Manual end-to-end verification:

1. Start Floci and the Phase 2 backend.
2. Ensure Phase 1 resources and the Phase 3 Lambda are deployed.
3. Select a PNG, JPEG, or PDF under 25 MB.
4. Confirm progress reaches 100% and a `PENDING` card appears.
5. With auto-refresh enabled, confirm the card transitions to `COMPLETED` or `FAILED`.
6. Open a completed document and verify metadata and temporary download links.
7. Delete the document and confirm it disappears.

## Configuration

| Variable | Purpose |
|---|---|
| `VITE_API_BASE_URL` | Optional backend origin; empty uses the Vite `/api` proxy |

## Layout

| Path | Purpose |
|---|---|
| `src/components/` | Upload dropzone, status cards, and detail modal |
| `src/services/api.js` | Axios API client and Problem Detail error messages |
| `src/services/upload.js` | Presigned S3 upload with progress events |
| `src/utils/documents.js` | File validation and display formatting |
| `src/App.jsx` | State orchestration, polling, detail, upload, and deletion |

## Known gaps

- Polling pauses when no in-flight document exists. New status created outside this browser appears after a manual page
  refresh.
- The S3 bucket CORS policy must allow the exact presigned PUT method, `Content-Type` header, and frontend origin.
- Browser preview displays thumbnail or metadata; raw PDF rendering is intentionally delegated to the download URL.
- Temporary URLs can expire while a detail modal remains open. Reopen the document to request fresh URLs.
