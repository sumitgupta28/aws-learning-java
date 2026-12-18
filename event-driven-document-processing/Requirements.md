# System Requirements & Architecture: Event-Driven Media & Document Processing Platform

This document defines the technical specifications, architecture, security guardrails, and phased implementation plan for the **Event-Driven Media & Document Processing Platform**. The system is designed to run **100% locally via Floci** (AWS emulator) and deploy cleanly to **real AWS infrastructure** using the exact same application code and parameterized Terraform modules.

---

## 1. Architecture & Core Workflow

The platform allows users to upload images and PDFs asynchronously, process them in the background (thumbnails, metadata/text extraction), and serve the processed outputs securely.

1. **Upload Initiation (Control Plane):** The React frontend calls `POST /api/v1/documents/upload-url` on the Spring Boot API. The API generates a unique `documentId`, writes an initial record (`status = PENDING`) to DynamoDB, and returns a **presigned S3 PUT URL**.
2. **Direct-to-S3 Ingest:** The browser uploads the raw file directly to the **S3 Ingest Bucket** using the presigned URL (never streaming file bytes through the backend API).
3. **Event-Driven Processing:** An `S3:ObjectCreated` event triggers an **AWS Lambda** function. The processor:
   - Reads the raw file from the ingest bucket.
   - Generates a thumbnail (for images) or extracts metadata/page count/text summary (for PDFs).
   - Writes the processed output to the **S3 Processed Bucket**.
   - Updates the DynamoDB record (`status = COMPLETED`, `processedKey`, `thumbnailKey`, `metadata`, `updatedAt`).
   - On unrecoverable error, routes to a Dead-Letter Queue (**SQS DLQ**) and updates DynamoDB (`status = FAILED`, `errorMessage`).
4. **Delivery & Status Polling:**
   - The React frontend displays real-time status (`PENDING` -> `PROCESSING` -> `COMPLETED` / `FAILED`) via polling (or SSE) against `GET /api/v1/documents`.
   - Processed assets are served via **CloudFront (OAC)** in AWS, or direct local S3 presigned GET URLs when running on **Floci**.

---

## 2. Repository Layout (Monorepo)

```text
/
├── backend/                  # Spring Boot 3.x API (Gradle Groovy DSL)
├── processor-lambda/         # Java 17+ / 21 AWS Lambda handler (Gradle Groovy DSL)
├── frontend/                 # React + Vite + Tailwind CSS
├── infra/
│   ├── modules/              # Reusable Terraform modules (s3, dynamodb, iam, lambda, sqs)
│   └── envs/
│       ├── local/            # Floci overrides (local endpoints, no CloudFront/Route53)
│       └── aws/              # Production AWS (OAC, CloudFront, CloudWatch Alarms, Route53)
├── docker-compose.yml        # Local Floci + optional local tooling
├── .env.example              # Local environment configuration template
└── Makefile                  # Unified developer commands
```

---

## 3. Component Specifications

### 3.1 Backend (`backend/` — Java 17+, Spring Boot 3.x, Gradle Groovy DSL)

* **Build Tool:** Gradle using **Groovy DSL** (`build.gradle`, `settings.gradle`).
* **Dependencies:**
  * Spring Web
  * AWS SDK v2 (`s3`, `s3presigner`, `dynamodb`, `dynamodb-enhanced`)
  * Spring Boot Actuator
  * Validation
  * Lombok (optional)
  * Structured JSON logging (Logstash Logback Encoder or Spring Boot 3.4+ structured logging)
* **Strict Package Layering:**
  * `controller/` — REST endpoints, request validation, HTTP status mapping.
  * `service/` — Business logic, presigned URL generation, DynamoDB state transitions.
  * `dto/` — Immutable Java `record` classes for requests/responses.
  * `repository/` — DynamoDB Enhanced Client persistence layer.
  * `model/` — Domain entities and status enums (`PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`).
  * `config/` — AWS SDK v2 client beans driven strictly by environment variables (`AWS_ENDPOINT_URL`, `AWS_REGION`, bucket names, table names).
  * `exceptions/` — Global `@RestControllerAdvice` returning RFC 7807 Problem Details.
* **API Endpoints:**
  * `POST /api/v1/documents/upload-url` — Request presigned PUT URL & create `PENDING` record.
  * `GET /api/v1/documents` — List documents with status, timestamps, and metadata.
  * `GET /api/v1/documents/{id}` — Retrieve single document details + download/preview URL.
  * `DELETE /api/v1/documents/{id}` — Soft/hard delete record and S3 objects.
  * `GET /actuator/health` — Readiness/liveness check.

### 3.2 Processor (`processor-lambda/` — Java 17+, Gradle Groovy DSL)

* Lightweight, fast-startup Lambda handler implementing `RequestHandler<S3Event, String>`.
* Build a fat JAR using the Gradle Shadow plugin (`shadowJar`) for deployment to both **Floci** and **AWS Lambda**.
* **Idempotency:** Check DynamoDB before reprocessing if an S3 event is redelivered.
* **Processing Libraries:** Use `Thumbnailator` or standard `ImageIO` for image resizing, and `Apache PDFBox` for PDF metadata/text extraction.
* **Logging:** Emit structured JSON logs containing `documentId`, `bucket`, `key`, `processingTimeMs`, and `status`.

### 3.3 Frontend (`frontend/` — React + Vite + Tailwind CSS)

* Modern, clean, responsive UI with dark/light clarity.
* **Core Features:**
  * Drag-and-drop upload zone accepting `.png`, `.jpg`, `.jpeg`, `.pdf` with client-side validation (file type & max size).
  * Upload progress bar executing direct `PUT` to the presigned S3 URL.
  * Live document dashboard table/grid showing status badges (`PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`), file size, extracted metadata, and thumbnail/download preview.
  * Auto-polling toggle for in-flight `PENDING`/`PROCESSING` items.
* **Configuration:** Environment-driven API base URL (`VITE_API_BASE_URL`).

---

## 4. Infrastructure as Code (`infra/` — Terraform)

### 4.1 Dual-Target Parity (Floci Local vs. AWS Cloud)

* Never hardcode endpoints, account IDs, or credentials.
* Use a single set of Terraform modules in `infra/modules/` for shared resources:
  * `s3_ingest_bucket` — With CORS configured for browser direct PUT uploads.
  * `s3_processed_bucket` — Private; public access blocked.
  * `dynamodb_table` — `documents` table with `PAY_PER_REQUEST`, PK: `documentId`.
  * `sqs_dlq` — Dead-Letter Queue for failed Lambda executions.
  * `iam` — Least-privilege execution role for Lambda and API policy.
  * `lambda` — Processor function + S3 `ObjectCreated` notification trigger.

### 4.2 Environment Split

* **`infra/envs/local/main.tf`:** Points the AWS Terraform provider to the Floci endpoint (`skip_credentials_validation = true`, `skip_metadata_api_check = true`, `s3_use_path_style = true`). Outputs local endpoints, bucket names, and table names.
* **`infra/envs/aws/main.tf`:** Standard AWS provider. Adds production-only resources: CloudFront distribution with Origin Access Control (OAC) pointing to `s3_processed_bucket`, optional Route 53 alias record, and CloudWatch Alarms for Lambda errors and DLQ message count.

### 4.3 Local Floci Compatibility Rules

* Always configure AWS SDK v2 S3 clients with `forcePathStyle(true)` **only** when `aws.endpoint-url` is explicitly set (local Floci mode), so real AWS uses standard virtual-hosted-style URLs.
* Provide a `docker-compose.yml` to boot Floci cleanly with health checks.
* Ensure presigned URLs returned by Spring Boot use the browser-accessible host/port when running locally.

---

## 5. Security & Production Readiness Guardrails

* **Least Privilege IAM:** Lambda execution role must only allow:
  * `s3:GetObject` on the ingest bucket
  * `s3:PutObject` on the processed bucket
  * `dynamodb:GetItem` / `UpdateItem` on the documents table
  * `sqs:SendMessage` on the DLQ
  * CloudWatch Logs write permissions
* **S3 Security:** Block all public access on both buckets. Enforce strict CORS rules for the React origin only.
* **Observability:** Correlation ID (`documentId` / `requestId`) propagated via MDC across HTTP requests and Lambda logs.
* **No Secrets in Code:** Use `.env.example` for local config and environment variables/IAM roles for AWS.

---

## 6. Phased Implementation Plan (Execute Incrementally)

Always build and verify one phase at a time before moving to the next:

1. **Phase 1: Local Infra & Floci Bootstrap** — Create `docker-compose.yml` for Floci, `infra/modules/`, and `infra/envs/local/`. Apply Terraform and verify buckets, DynamoDB table, DLQ, and IAM roles exist locally.
2. **Phase 2: Backend API (`backend/`)** — Scaffold Spring Boot Gradle Groovy project, wire AWS SDK v2 with Floci endpoint toggle, implement presigned URL endpoint and DynamoDB CRUD, and add unit tests.
3. **Phase 3: Processor Lambda (`processor-lambda/`)** — Implement S3 event handler for image thumbnails and PDF metadata, build `shadowJar`, deploy to Floci via Terraform, and test end-to-end with an S3 upload.
4. **Phase 4: Frontend (`frontend/`)** — Build React + Vite + Tailwind UI with drag-and-drop direct-to-S3 upload, status polling, and asset preview.
5. **Phase 5: AWS Production Parity (`infra/envs/aws/`)** — Add CloudFront OAC, CloudWatch dashboard/alarms, and optional Route 53 wiring. Include a `DEPLOYMENT_AWS.md` validation checklist.

---

## Execution Directive

Start by confirming the repository structure and implementing **Phase 1**. Do not skip ahead or leave placeholder `TODO` implementations.
