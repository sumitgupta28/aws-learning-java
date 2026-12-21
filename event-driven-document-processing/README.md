# Event-Driven Media & Document Processing Platform

A Java 21 and React reference platform for direct-to-S3 uploads and asynchronous image/PDF processing. It combines a
Spring Boot control-plane API, an AWS Lambda processor, DynamoDB lifecycle state, and a React monitoring dashboard.
The same application components are configured for local Floci and real AWS endpoints.

## Decision: problem / alternatives / chosen approach

- **Problem:** Uploading and processing documents through the API would tie request latency, memory, and scaling to file
  size while making retries and observability harder.
- **Alternatives:** Multipart uploads through Spring Boot, scheduled S3 polling, or a local-only processor relay.
- **Chosen approach:** The browser receives a presigned S3 PUT URL, uploads directly, and S3 emits an event to a Java
  Lambda. DynamoDB is the authoritative lifecycle store, while the API generates temporary access URLs and the UI polls
  processing state.

```mermaid
flowchart LR
    UI[React UI :5179] -->|Create upload URL| API[Spring Boot API :8099]
    API -->|PENDING document| DDB[(DynamoDB)]
    API -->|Presigned PUT| UI
    UI -->|Upload bytes| INGEST[(S3 ingest bucket)]
    INGEST -->|ObjectCreated event| LAMBDA[Java 21 processor Lambda]
    LAMBDA -->|Image thumbnail / PDF metadata| PROCESSED[(S3 processed bucket)]
    LAMBDA -->|PROCESSING / COMPLETED / FAILED| DDB
    LAMBDA -. retries exhausted .-> DLQ[SQS DLQ]
    UI -->|Poll and presigned downloads| API
    API --> DDB
    API --> PROCESSED
```

## Project status

| Phase | Status | Purpose |
|---|---|---|
| Phase 0 | Implemented and verified | Floci probe for S3-to-Lambda, DynamoDB, retry, and SQS DLQ behavior |
| Phase 1 | Implemented; awaiting local end-to-end verification | Reusable Terraform modules and `infra/envs/local` |
| Phase 2 | Implemented and tested | Spring Boot document API and presigned upload/download URLs |
| Phase 3 | Implemented and tested | Java Lambda for image thumbnails and PDF metadata |
| Phase 4 | Implemented and tested | React upload and processing dashboard |
| Phase 5 | Implemented and Terraform-validated | AWS production parity, CloudFront, monitoring, optional domain |

The application modules are usable together after applying the implemented Phase 1 local environment. See
[requirements.md](./requirements.md) for the complete specification and [PHASE0_RESULTS.md](./PHASE0_RESULTS.md) for the
proven local event contract.

## Layout

| Path | Contents |
|---|---|
| `backend/` | Phase 2 Spring Boot API, DynamoDB repository, presigning, RFC 7807 errors |
| `processor-lambda/` | Phase 3 S3-event Lambda, image/PDF processing, idempotent state transitions |
| `frontend/` | Phase 4 React/Vite/Tailwind upload and monitoring UI |
| `phase0/` | Verified Floci infrastructure and Lambda probe |
| `infra/` | Shared Terraform modules plus Floci and AWS environments |
| `requirements.md` | Architecture, constraints, and five-phase implementation plan |
| `DEPLOYMENT_AWS.md` | Draft Phase 5 AWS deployment and validation runbook |
| `Makefile` | Phase build, test, run, reset, and verification commands |
| `.env.example` | Local application and AWS-emulator configuration |

## Ports and external services

| Component | Port | External service |
|---|---:|---|
| Floci | `4566` | S3, DynamoDB, Lambda, IAM, STS, SQS emulation |
| Spring Boot API | `8099` | Floci or AWS S3/DynamoDB |
| React/Vite UI | `5179` | Spring Boot API |
| Swagger UI | `8099` | Spring Boot OpenAPI |

The Phase 0 Docker network is `edp-phase0-net`. Lambda containers reach Floci as `http://floci:4566`; host applications
and browsers use `http://localhost:4566`.

## Prerequisites

- Java 21
- Node.js 20+
- npm
- Docker with Compose
- Terraform 1.15+ and AWS CLI for Phase 0 infrastructure verification
- `jq` for the documented shell verification

## Quick start

Run every command from this directory:

```bash
cd event-driven-document-processing
```

### 1. Start Floci

```bash
make phase0-start
```

The Floci container mounts the Docker socket because its Lambda emulator launches runtime containers. Do not run another
service on port `4566`. `make phase0-stop` preserves the named Floci volume; `make phase0-reset` deletes the Phase 0
Terraform resources and volume.

### 2. Configure the applications

```bash
set -a
source .env.example
set +a
```

The defaults expect:

| Resource | Default |
|---|---|
| Ingest bucket | `edp-local-ingest` |
| Processed bucket | `edp-local-processed` |
| Documents table | `edp-local-documents` with partition key `documentId` |

Apply the Phase 1 environment to create them:

```bash
make phase3-build
make phase1-apply
```

Phase 0 creates separate probe resources and does not satisfy the application modules.

### 3. Run the backend

```bash
make phase2-run
```

Verify:

```bash
curl -fsS http://localhost:8099/actuator/health | jq
```

Swagger UI is available at <http://localhost:8099/swagger-ui/index.html>.

### 4. Build the processor

```bash
make phase3-build
```

Artifact:

```text
processor-lambda/build/libs/document-processor.jar
```

Lambda handler:

```text
com.example.document.processor.DocumentLambdaHandler::handleRequest
```

The function must use Java 21 and receive `DOCUMENT_INGEST_BUCKET`, `DOCUMENT_PROCESSED_BUCKET`,
`DOCUMENT_TABLE_NAME`, `AWS_REGION`, and, for Floci, `AWS_ENDPOINT_URL=http://floci:4566`.

### 5. Run the frontend

In a separate terminal:

```bash
make phase4-install
make phase4-run
```

Open <http://localhost:5179>. Vite proxies `/api` to `http://localhost:8099`.

## Workflow

1. The UI validates a PNG, JPEG, or PDF of at most 25 MB.
2. `POST /api/v1/documents/upload-url` creates a `PENDING` DynamoDB record and returns a presigned PUT URL.
3. The browser uploads file bytes directly to S3.
4. S3 `ObjectCreated:*` invokes the Lambda with `uploads/<documentId>/<file>`.
5. The Lambda conditionally claims `PENDING -> PROCESSING`.
6. Images are copied to the processed bucket and receive a proportional 320px PNG thumbnail. PDFs receive metadata and
   a bounded UTF-8 text summary.
7. The record becomes `COMPLETED`; unrecoverable errors become `FAILED` and are rethrown for retry/DLQ delivery.
8. The UI polls while work is `PENDING` or `PROCESSING`, then displays metadata, previews, and temporary downloads.

## API

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/documents/upload-url` | Create pending record and presigned S3 PUT URL |
| `GET` | `/api/v1/documents` | List newest-first document state |
| `GET` | `/api/v1/documents/{id}` | Return state and temporary original/processed URLs |
| `DELETE` | `/api/v1/documents/{id}` | Delete associated S3 objects and DynamoDB record |

## Tests and builds

Run the independent gates:

```bash
make phase0-build
make phase2-test phase2-build
make phase3-test phase3-build
make phase4-test phase4-build
```

Run the verified Phase 0 event path:

```bash
make phase0-verify
```

Expected Phase 0 outcomes include a `COMPLETED` DynamoDB marker, an intentional failure marker, and a DLQ message after
retry. This command provisions and tests only the isolated probe resources, not the Phase 2–4 application tables and
buckets.

## Configuration

| Variable | Component | Purpose |
|---|---|---|
| `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` | Local backend/CLI | Floci credentials (`test` / `test`) |
| `AWS_REGION` | Backend/Lambda | AWS region |
| `AWS_ENDPOINT_URL` | Backend | Optional Floci endpoint; empty uses real AWS |
| `AWS_PRESIGN_ENDPOINT_URL` | Backend | Browser-accessible presigning endpoint |
| `DOCUMENT_INGEST_BUCKET` | Backend/Lambda | Raw upload bucket |
| `DOCUMENT_PROCESSED_BUCKET` | Backend/Lambda | Processed object bucket |
| `DOCUMENT_TABLE_NAME` | Backend/Lambda | DynamoDB document table |
| `DOCUMENT_PRESIGN_DURATION` | Backend | ISO-8601 URL lifetime |
| `SERVER_PORT` | Backend | API port |
| `CORS_ALLOWED_ORIGINS` | Backend | Comma-separated browser origins |
| `VITE_API_BASE_URL` | Frontend | Optional deployed API origin; empty uses Vite proxy |

Lambda containers must use `http://floci:4566`, while host-side commands and backend development use
`http://localhost:4566`.

## AWS deployment

[DEPLOYMENT_AWS.md](./DEPLOYMENT_AWS.md) documents the implemented Phase 5 CloudFront OAC, CloudWatch, and optional
Route 53/ACM deployment. Real AWS deployments must use an execution role instead of the local `test` credentials and
should scope S3, DynamoDB, SQS, and logging permissions to the deployed resources.

## Design notes and known gaps

- Phase 1 infrastructure is implemented but requires a running Floci daemon for end-to-end apply verification.
- The Phase 2 and Phase 3 application schemas are coordinated but maintained in separate modules because the Lambda is
  deployed as a fat JAR.
- S3 output and the final DynamoDB transition are not transactional. A production design should add lease expiry or a
  retry-safe state machine for interrupted `PROCESSING` records.
- Deletion is hard deletion and can race active processing.
- Phase 4 polling stops when no in-flight document exists; externally created updates appear after a refresh.
- Presigned URLs expire; reopening a document requests fresh access URLs.
- The project is a learning reference, not a complete production security, authentication, tenancy, or high-availability
  design.
