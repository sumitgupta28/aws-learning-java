# Phase 2 Document Backend

Spring Boot 3.5 and Java 21 API for direct-to-S3 uploads and DynamoDB-backed document status. The backend never receives
uploaded file bytes: it creates a presigned S3 PUT URL, persists a `PENDING` document record, and serves status and
temporary asset URLs to the Phase 4 frontend.

## Decision: problem / alternatives / chosen approach

- **Problem:** Upload processing requires fast client-to-S3 transfer while the API remains the control plane for
  document state.
- **Alternatives:** Stream files through Spring Boot, poll S3 without state records, or couple the API to the local
  emulator.
- **Chosen approach:** AWS SDK v2 clients use environment-driven endpoint overrides. Only local mode enables S3
  path-style access, while AWS mode uses the SDK defaults. DynamoDB stores authoritative status and S3 presigned URLs
  provide bounded upload/download access.

```mermaid
flowchart LR
    Client[API client / Phase 4 UI] -->|POST upload metadata| API[Spring Boot API]
    API -->|PutItem PENDING| DDB[(DynamoDB documents)]
    API -->|Presign PUT| S3[(S3 ingest bucket)]
    Client -->|PUT bytes using presigned URL| S3
    Client -->|GET list/detail| API
    API -->|Scan/GetItem| DDB
    API -->|Presign GET| Processed[(S3 processed bucket)]
```

## Layout

| Path | Purpose |
|---|---|
| `document/controller/` | REST endpoints and OpenAPI metadata |
| `document/service/` | Upload validation, presigning, status reads, deletion |
| `document/repository/` | DynamoDB Enhanced Client persistence |
| `document/domain/` | `DocumentRecord` and processing lifecycle |
| `document/dto/` | Immutable request and response records |
| `document/mapper/` | Domain-to-API mapping |
| `document/exception/` | Feature exceptions |
| `config/` | AWS clients, clock, CORS, and typed properties |
| `exception/` | RFC 7807 global exception handling |

## Prerequisites

Java 21 and Phase 1 S3/DynamoDB resources (or equivalent existing Floci resources) with:

| Resource | Environment variable | Default |
|---|---|---|
| Ingest bucket | `DOCUMENT_INGEST_BUCKET` | `edp-local-ingest` |
| Processed bucket | `DOCUMENT_PROCESSED_BUCKET` | `edp-local-processed` |
| Documents table, partition key `documentId` | `DOCUMENT_TABLE_NAME` | `edp-local-documents` |

Local Floci credentials come from `AWS_ACCESS_KEY_ID=test` and `AWS_SECRET_ACCESS_KEY=test`. The endpoint defaults to an
empty value, so real AWS uses normal SDK endpoints. For Floci, set `AWS_ENDPOINT_URL=http://localhost:4566`. Use
`AWS_PRESIGN_ENDPOINT_URL` when the API server and browser reach Floci through different hostnames.

## Run

Run all commands from `event-driven-document-processing/`.

```bash
set -a
source .env.example
set +a
make phase2-run
```

Swagger UI is available at <http://localhost:8099/swagger-ui/index.html>. Liveness and readiness endpoints are
`/actuator/health/liveness` and `/actuator/health/readiness`.

## API verification

```bash
curl -sS -H 'Content-Type: application/json' \
  -d '{"fileName":"invoice.pdf","contentType":"application/pdf","sizeBytes":12}' \
  http://localhost:8099/api/v1/documents/upload-url | jq
```

Expected result: HTTP 201, a generated `documentId`, an `uploads/<documentId>/invoice.pdf` object key, and a 15-minute
presigned PUT URL. Upload the file by sending the exact bytes with the returned content type:

```bash
curl -X PUT -H 'Content-Type: application/pdf' \
  --data-binary @invoice.pdf '<presigned-url>'
curl -sS http://localhost:8099/api/v1/documents | jq
curl -sS http://localhost:8099/api/v1/documents/<documentId> | jq
curl -i -X DELETE http://localhost:8099/api/v1/documents/<documentId>
```

The configured S3 buckets and DynamoDB table must already exist. This Phase 2 module does not create infrastructure.
Floci persistence is in the shared project Docker volume; stopping containers preserves data, while `down -v` removes it.
Port `8099` can be changed with `SERVER_PORT`.

## Tests and build

```bash
make phase2-test
make phase2-build
```

Tests cover presigning and pending state, file validation, status ordering, temporary download URLs, S3/DynamoDB
deletion, REST validation, and RFC 7807 not-found handling. The Phase 3 processor will transition the persisted record
from `PENDING` through `PROCESSING` to `COMPLETED` or `FAILED`.

## Configuration

| Variable | Purpose |
|---|---|
| `AWS_REGION` | AWS region; default `us-east-1` |
| `AWS_ENDPOINT_URL` | Optional Floci endpoint; empty uses real AWS |
| `AWS_PRESIGN_ENDPOINT_URL` | Optional browser-accessible presigning endpoint |
| `DOCUMENT_INGEST_BUCKET` | Raw upload bucket |
| `DOCUMENT_PROCESSED_BUCKET` | Processed object and thumbnail bucket |
| `DOCUMENT_TABLE_NAME` | DynamoDB document table |
| `DOCUMENT_PRESIGN_DURATION` | ISO-8601 URL lifetime |
| `CORS_ALLOWED_ORIGINS` | Comma-separated browser origins |
| `SERVER_PORT` | API port; default `8099` |

## Design notes and known gaps

- Phase 1 infrastructure is a prerequisite and is not implemented by this backend.
- The upload record is saved after successful presigning. A DynamoDB failure leaves an unused URL, avoiding an orphan
  pending record from a failed signing operation.
- Deletion is hard deletion. If S3 deletion fails, the record is retained and the API returns a storage error.
- S3 and DynamoDB permissions should be scoped to the configured buckets/table. No AWS credentials are committed.
