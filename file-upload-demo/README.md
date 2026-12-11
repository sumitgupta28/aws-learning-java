# File Upload Demo — Spring Boot + React + S3

Demonstrates four ways to upload a file to S3, side by side:

## Decision: problem / alternatives / chosen approach

- **Problem:** No single upload path is ideal for every file size, network, retry, and backend-load requirement.
- **Alternatives:** Standardize on one proxied upload, or always expose direct S3 access.
- **Chosen approach:** Implement multipart, resumable chunked, presigned single-part, and presigned multipart uploads
  side by side so their limits and trade-offs can be compared locally.

```mermaid
flowchart LR
    UI[React upload UI] -->|server upload| API[Spring Boot API]
    API --> S3[(Floci or AWS S3)]
    UI -->|presigned single or multipart URL| S3
    API -->|stage chunks / sign parts / complete upload| S3
```

| Option | How it works | Bytes go through backend? |
|---|---|---|
| **Multipart** | One `multipart/form-data` POST; backend streams the file into S3. | Yes |
| **Chunked** | Browser slices the file and PUTs each chunk (retried up to 3×). Backend stages chunks on disk, then assembles them in order and streams one object to S3. | Yes |
| **Pre-signed URL** | Backend issues a time-limited S3 PUT URL; browser uploads straight to S3, then asks backend to confirm. | No |
| **Pre-signed multipart** | Backend starts an S3 multipart upload and signs one URL per part; browser PUTs the parts straight to S3 (4 in parallel, retried), collects their ETags, then the backend completes the upload. | No |

### Size limits

| Option | Floci (local) | AWS S3 |
|---|---|---|
| Multipart | 200 MB (`spring.servlet.multipart.max-request-size`) | same |
| Chunked | ~2 GB (backend stores the assembled file with one PUT) | 5 GB |
| Pre-signed URL | ~2 GB (single PUT; Floci returns 413 above it, in any storage mode) | 5 GB |
| Pre-signed multipart | ~2 GB in memory mode; larger with `FLOCI_STORAGE_SERVICES_S3_MODE=persistent` | 5 TB (10,000 parts) |

The UI shows the limit for the selected option, and blocks or warns before uploading a file that is too large.

Every file lands in bucket `file-upload-demo` under a prefix matching its method: `multipart/`, `chunked/`, `presigned/`, `presigned-multipart/`.

## Stack

- **file-upload-demo/backend/** — Java 21, Spring Boot 3.5, Gradle (Kotlin DSL), AWS SDK v2
- **file-upload-demo/frontend/** — React 19 + TypeScript + Vite, axios (upload progress)
- **S3** — Floci local AWS emulator at `http://localhost:4566`

## Prerequisites

- JDK 21 (Gradle toolchain picks it up automatically)
- Node 20+
- Floci running on port 4566 (`docker run -d -p 4566:4566 -e FLOCI_STORAGE_SERVICES_S3_MODE=persistent floci/floci:latest`).
  Persistent mode is only needed for objects over ~2 GB; the default memory mode caps every object at 2,147,483,639 bytes.
- Docker (only for the backend integration test, which starts its own Floci container)

## Run

```bash
# 1. Backend (creates bucket + CORS rule on startup if missing)
cd file-upload-demo/backend
./gradlew bootRun

# 2. Frontend (separate terminal)
cd file-upload-demo/frontend
npm install
npm run dev
```

Open http://localhost:5173, pick an option, choose a file, click **Upload**.

The Vite dev server proxies `/api` to `localhost:8080`, so the backend needs no CORS config.
The pre-signed PUT goes from the browser directly to Floci, which is why the bucket has a CORS rule for `http://localhost:5173`
(Vite runs with `strictPort` so the origin always matches).

## API

| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/api/uploads/multipart` | form field `file` | `UploadResult` |
| POST | `/api/uploads/chunked/init` | `{fileName, fileSize, contentType, totalChunks}` | `{uploadId}` |
| PUT | `/api/uploads/chunked/{uploadId}/chunks/{index}` | raw bytes (`application/octet-stream`) | 204 |
| GET | `/api/uploads/chunked/{uploadId}` | — | `{uploadId, fileName, totalChunks, receivedChunks}` |
| POST | `/api/uploads/chunked/{uploadId}/complete` | — | `UploadResult` |
| POST | `/api/uploads/presigned` | `{fileName, contentType}` | `{uploadUrl, key, contentType, expiresAt}` |
| POST | `/api/uploads/presigned/confirm` | `{key}` | `UploadResult` |
| POST | `/api/uploads/presigned-multipart/init` | `{fileName, contentType, fileSize}` | `{uploadId, key, contentType, partSize, parts: [{partNumber, url}], expiresAt}` |
| PUT | *(each `parts[].url`, straight to S3)* | bytes `[(n-1)·partSize, n·partSize)` of the file | `ETag` response header |
| POST | `/api/uploads/presigned-multipart/complete` | `{key, uploadId, parts: [{partNumber, eTag}]}` | `UploadResult` |
| POST | `/api/uploads/presigned-multipart/abort` | `{key, uploadId}` | 204 |
| GET | `/api/files` | — | `[{key, size, lastModified}]` |

`UploadResult = {key, size, method}`. Errors are RFC 7807 `ProblemDetail` JSON
(400 invalid / missing chunks, 404 unknown upload id or object, 413 too large, 502 S3 failure).

### curl examples

```bash
# Multipart
curl -F file=@photo.jpg http://localhost:8080/api/uploads/multipart

# Chunked (2 chunks)
split -b 5242880 big.bin part_
ID=$(curl -s -H 'Content-Type: application/json' \
  -d '{"fileName":"big.bin","fileSize":'$(stat -f%z big.bin)',"totalChunks":2}' \
  http://localhost:8080/api/uploads/chunked/init | jq -r .uploadId)
curl -X PUT -H 'Content-Type: application/octet-stream' --data-binary @part_aa http://localhost:8080/api/uploads/chunked/$ID/chunks/0
curl -X PUT -H 'Content-Type: application/octet-stream' --data-binary @part_ab http://localhost:8080/api/uploads/chunked/$ID/chunks/1
curl -X POST http://localhost:8080/api/uploads/chunked/$ID/complete

# Pre-signed
R=$(curl -s -H 'Content-Type: application/json' -d '{"fileName":"doc.pdf","contentType":"application/pdf"}' \
  http://localhost:8080/api/uploads/presigned)
curl -X PUT -H 'Content-Type: application/pdf' --data-binary @doc.pdf "$(echo $R | jq -r .uploadUrl)"
curl -H 'Content-Type: application/json' -d "{\"key\":\"$(echo $R | jq -r .key)\"}" \
  http://localhost:8080/api/uploads/presigned/confirm
```

## Configuration (`file-upload-demo/backend/src/main/resources/application.yml`)

| Property | Default | Notes |
|---|---|---|
| `app.s3.endpoint` | `http://localhost:4566` | Blank = real AWS (default credential chain) |
| `app.s3.bucket` | `file-upload-demo` | |
| `app.s3.presign-expiry` | `15m` | |
| `app.s3.init-bucket` | `true` | Create bucket + CORS on startup |
| `app.s3.cors-origins` | `http://localhost:5173` | Origins allowed to PUT pre-signed URLs |
| `app.chunk.temp-dir` | `${java.io.tmpdir}/file-upload-demo/chunks` | Chunk staging area |
| `spring.servlet.multipart.max-file-size` | `200MB` | Multipart limit |

`file-upload-demo/scripts/setup-s3.sh` creates the bucket + CORS manually if you turn `init-bucket` off.

## Tests

```bash
cd file-upload-demo/backend && ./gradlew test   # unit + WebMvc + end-to-end IT (Testcontainers Floci; needs Docker)
cd file-upload-demo/frontend && npm test        # Vitest
```

## Demo limitations

- Chunked upload sessions live in memory: lost on restart, not shared across instances, and abandoned sessions are never cleaned up.
  Production would use a DB/Redis for state, or S3's native multipart upload API.
- Chunks are uploaded sequentially; parallel chunk uploads would be faster.
- Floci does not verify pre-signed URL signatures or Content-Type. Real S3 rejects a PUT whose `Content-Type` differs from the signed one (403).
- Pre-signed multipart: all part URLs are signed up front and expire after `app.s3.presign-expiry` (15m), so a very slow
  upload can run out of time. Production would sign parts in batches or on demand, and add a bucket lifecycle rule to
  clean up incomplete multipart uploads that were never aborted (e.g. browser tab closed).
- No authentication — anyone who can reach the backend can upload.
