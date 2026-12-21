# Phase 3 Document Processor Lambda

Java 21 S3-event Lambda for images and PDFs. It claims `PENDING` documents in DynamoDB, writes processed objects to S3,
stores lifecycle metadata, and rethrows unrecoverable failures so the configured Lambda asynchronous destination can
retry and deliver them to SQS.

## Decision: problem / alternatives / chosen approach

- **Problem:** An S3 upload event may be redelivered and processing must not duplicate output or overwrite completed
  state.
- **Alternatives:** Put every object directly into `COMPLETED`, process without durable state, or use a separate local
  relay.
- **Chosen approach:** The Lambda conditionally transitions only `PENDING -> PROCESSING`. `COMPLETED` events return
  without work, failures are persisted as `FAILED` and rethrown, and retries of a failed event are also rethrown for
  normal Lambda DLQ routing.

```mermaid
flowchart LR
    S3[(Ingest S3)] -->|ObjectCreated uploads/documentId/file| Lambda[Java 21 processor]
    Lambda -->|Conditional PENDING to PROCESSING| DDB[(Documents table)]
    Lambda -->|Download source| S3
    Lambda -->|Image copy + PNG thumbnail| Processed[(Processed S3)]
    Lambda -->|PDF metadata + text summary| Processed
    Lambda -->|COMPLETED or FAILED| DDB
    Lambda -. asynchronous retries exhausted .-> DLQ[SQS DLQ]
```

## Processing behavior

| Content type | Output |
|---|---|
| `image/png`, `image/jpeg` | Original copied to `processed/<documentId>/<file>` and a PNG thumbnail at `thumbnails/<documentId>/thumbnail.png` |
| `application/pdf` | Extracted page, title, author, subject, and text-count metadata plus a bounded UTF-8 text summary at `processed/<documentId>/<file>-metadata.txt` |

Thumbnails are scaled proportionally to a maximum 320-pixel edge. Unsupported MIME types and encrypted PDFs fail.
S3 event keys must use the Phase 2 format `uploads/<documentId>/<file>`.

## Build

Run from `event-driven-document-processing/`:

```bash
make phase3-test
make phase3-build
```

The deployable fat JAR is `processor-lambda/build/libs/document-processor.jar`.

## Lambda deployment contract

Handler:

```text
com.example.document.processor.DocumentLambdaHandler::handleRequest
```

Runtime: Java 21. Recommended initial memory: 512 MB or more; PDFBox and image transformations benefit from additional
memory for large accepted files. The Phase 2 API allows files up to 25 MB.

| Variable | Purpose |
|---|---|
| `AWS_REGION` | AWS region |
| `AWS_ENDPOINT_URL` | Optional Floci endpoint; Lambda containers use `http://floci:4566`, not localhost |
| `DOCUMENT_INGEST_BUCKET` | S3 event source bucket |
| `DOCUMENT_PROCESSED_BUCKET` | Output and thumbnail bucket |
| `DOCUMENT_TABLE_NAME` | DynamoDB table with `documentId` partition key |

The Lambda execution role must allow:

- `s3:GetObject` on the ingest bucket.
- `s3:PutObject` on the processed bucket.
- `dynamodb:GetItem` and `dynamodb:UpdateItem` on the documents table.
- CloudWatch Logs writes.
- SQS `SendMessage` is needed by the Lambda asynchronous DLQ service path when configured by the platform.

Configure an S3 `ObjectCreated:*` notification for the ingest bucket and an asynchronous invocation destination or
dead-letter queue. Preserve the Phase 0's one retry configuration for this learning demo, or raise it intentionally for
production.

## Local verification

Phase 1 must first create the ingest bucket, processed bucket, documents table, Lambda role/function, S3 notification,
and DLQ. The current repository contains the validated Phase 0 probe infrastructure, but not the Phase 1 reusable
infrastructure yet.

For a locally deployed Phase 3 function, use:

```bash
aws --endpoint-url http://localhost:4566 s3 cp sample.png \
  s3://<ingest-bucket>/uploads/<document-id>/sample.png
aws --endpoint-url http://localhost:4566 dynamodb get-item \
  --table-name <documents-table> \
  --key '{"documentId":{"S":"<document-id>"}}'
aws --endpoint-url http://localhost:4566 s3 ls \
  s3://<processed-bucket>/thumbnails/<document-id>/
```

Expected result: the record becomes `COMPLETED`, `processedKey` and optional `thumbnailKey` are populated, `metadata`
contains dimensions or PDF fields, and `updatedAt` advances. For a malformed image or unsupported/encrypted PDF, the
record becomes `FAILED` and Lambda retries/exhaustion routes the original event to the configured DLQ.

## Tests

Tests cover conditional claiming, completed-event idempotency, failed-event retry behavior, image resizing, PDF metadata
extraction, and completion persistence. AWS clients are mocked so tests do not require Floci.

## Design notes and known gaps

- The processor trusts the Phase 2 record's stored MIME type, with an extension fallback for legacy records.
- S3 output and the final DynamoDB transition are not transactional. A retry sees `PROCESSING` and currently returns
  without reprocessing; production should add lease expiry/versioning or make object generation overwrite-safe.
- A failure is persisted before Lambda rethrows. A retry of `FAILED` is rethrown to preserve DLQ delivery, not replayed.
- Document deletion can race active processing in Phase 2; Phase 1/production workflows should disable deletion while
  an item is `PROCESSING`.
