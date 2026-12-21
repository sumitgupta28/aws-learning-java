# Phase 2 Results

The Phase 2 Spring Boot backend implements the document control-plane API and passes its focused unit tests. It is
ready to connect to Phase 1 resources named by `DOCUMENT_INGEST_BUCKET`, `DOCUMENT_PROCESSED_BUCKET`, and
`DOCUMENT_TABLE_NAME`.

## Implemented API

| Method | Path | Result |
|---|---|---|
| `POST` | `/api/v1/documents/upload-url` | Creates `PENDING` state and a presigned PUT URL |
| `GET` | `/api/v1/documents` | Lists documents newest first |
| `GET` | `/api/v1/documents/{id}` | Returns state and temporary original/processed URLs |
| `DELETE` | `/api/v1/documents/{id}` | Deletes known S3 objects and the DynamoDB record |

## Verification

```bash
make phase2-test
make phase2-build
```

The backend uses the same application code for Floci and AWS. Local mode is selected only by setting
`AWS_ENDPOINT_URL`; in that mode S3 path-style access is enabled and presigned URLs can use a separate
browser-accessible endpoint.

## Phase 3 readiness

- A DynamoDB record exists before a browser uploads to S3.
- `documentId` is encoded in the object key and processor metadata can recover it from the key.
- Lifecycle fields include `PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`, processed/thumbnail keys, metadata, and
  `errorMessage`.
- The Phase 3 Lambda can reuse this entity schema and apply conditional transitions for idempotency.
