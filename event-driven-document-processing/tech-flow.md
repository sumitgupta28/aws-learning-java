# Technical Flow: S3 Presigned URL Generation

## Purpose

The endpoint `POST /api/v1/documents/upload-url` is the upload control plane for the document platform. It accepts file
metadata, creates a DynamoDB record with status `PENDING`, and returns a short-lived S3 `PUT` URL. The browser then
uploads file bytes directly to S3, avoiding the latency, memory usage, and timeout risk of streaming the file through
the Spring Boot API.

## Architecture

```mermaid
sequenceDiagram
    participant B as Browser
    participant C as DocumentController
    participant S as DocumentService
    participant P as S3Presigner
    participant D as DynamoDB
    participant S3 as Ingest S3 bucket

    B->>C: POST /api/v1/documents/upload-url
    C->>C: Jakarta validation
    C->>S: createUploadUrl(file metadata)
    S->>S: Validate type and 25 MB limit
    S->>S: Generate documentId and sanitized object key
    S->>P: Sign PutObject(bucket, key, contentType, contentLength)
    P-->>S: Presigned PUT URL
    S->>D: Save PENDING document record
    S-->>C: documentId, objectKey, uploadUrl, expiresAt
    C-->>B: HTTP 201
    B->>S3: PUT bytes to presigned URL
```

## Gradle dependencies

The Spring Boot backend uses Gradle Groovy DSL and Java 21.

```groovy
dependencies {
    implementation platform('software.amazon.awssdk:bom:2.31.50')

    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-validation'
    implementation 'org.springframework.boot:spring-boot-starter-actuator'

    implementation 'software.amazon.awssdk:s3'
    implementation 'software.amazon.awssdk:dynamodb'
    implementation 'software.amazon.awssdk:dynamodb-enhanced'

    implementation 'org.springdoc:springdoc-openapi-starter-webmvc-ui:2.10.2'

    testImplementation 'org.springframework.boot:spring-boot-starter-test'
}
```

Why each dependency matters:

| Dependency | Role |
|---|---|
| `spring-boot-starter-web` | REST controller and JSON request/response handling |
| `spring-boot-starter-validation` | `@Valid`, `@NotBlank`, `@Positive`, and `@Size` validation |
| `software.amazon.awssdk:s3` | `S3Presigner`, `PutObjectRequest`, and S3 configuration |
| `software.amazon.awssdk:dynamodb` | Low-level DynamoDB client |
| `software.amazon.awssdk:dynamodb-enhanced` | Bean-based repository mapping for `DocumentRecord` |
| `springdoc-openapi-starter-webmvc-ui` | Swagger/OpenAPI endpoint documentation |
| AWS SDK BOM | Keeps all AWS SDK v2 module versions aligned |

## Step-by-step presigned URL generation

### 1. Client sends file metadata

```http
POST /api/v1/documents/upload-url
Content-Type: application/json

{
  "fileName": "invoice.pdf",
  "contentType": "application/pdf",
  "sizeBytes": 524288
}
```

Only metadata is sent. The file bytes are not included in this request.

### 2. Controller validates and delegates

`DocumentController` applies `@Valid` to `UploadUrlRequest` and delegates to `DocumentService`.

```java
@PostMapping("/upload-url")
@ResponseStatus(HttpStatus.CREATED)
public UploadUrlResponse createUploadUrl(@Valid @RequestBody final UploadUrlRequest request) {
    return documentService.createUploadUrl(request);
}
```

The DTO performs basic request-shape validation:

- `fileName`: required, at most 255 characters.
- `contentType`: required, at most 100 characters.
- `sizeBytes`: required and positive.

Invalid request bodies produce an RFC 7807 `400 Bad Request` response.

### 3. Service applies business validation

The service allows:

- `image/png`
- `image/jpeg`
- `application/pdf`

The maximum file size is 25 MB. File extension validation is not trusted alone because a browser-supplied extension is
not a security guarantee. The MIME type is normalized to lowercase before signing and persistence.

### 4. Generate the document identifier

A unique UUID becomes the `documentId`:

```java
String documentId = UUID.randomUUID().toString();
```

Using a server-generated identifier prevents a client from overwriting another user's predictable object key.

### 5. Build a safe S3 object key

The key follows:

```text
uploads/<documentId>/<sanitized-file-name>
```

For example:

```text
uploads/15974070-fb38-4ba4-8d88-a7e498f1274c/invoice.pdf
```

The filename is sanitized so unsupported characters become underscores. The document ID in the key lets the Phase 3
Lambda recover the DynamoDB partition key from an S3 event.

### 6. Build the exact `PutObjectRequest`

```java
PutObjectRequest putRequest = PutObjectRequest.builder()
        .bucket(properties.ingestBucket())
        .key(objectKey)
        .contentType(contentType)
        .contentLength(request.sizeBytes())
        .build();
```

`contentType` and `contentLength` are part of the operation being signed. The browser must send compatible request
headers/body characteristics when it performs the upload.

### 7. Sign the request

```java
PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
        .signatureDuration(properties.presignDuration())
        .putObjectRequest(putRequest)
        .build();

PresignedPutObjectRequest presigned =
        presigner.presignPutObject(presignRequest);
```

The default lifetime comes from:

```yaml
app:
  aws:
    presign-duration: ${DOCUMENT_PRESIGN_DURATION:PT15M}
```

The URL contains:

- HTTP method and object key.
- Bucket and signing endpoint.
- Credential scope.
- Signing timestamp and expiry.
- A cryptographic signature.
- Any required signed headers.

The backend never includes secret credentials in the JSON response. The AWS credentials are used only while calculating
the signature.

### 8. Persist authoritative state

After signing succeeds, the service saves:

```text
documentId
fileName
contentType
sizeBytes
ingestKey
status = PENDING
createdAt
updatedAt
```

This ordering avoids creating a pending record if signing fails. The DynamoDB item is the authoritative document state;
the presigned URL is a temporary capability to upload one object.

### 9. Return HTTP 201

Example response:

```json
{
  "documentId": "15974070-fb38-4ba4-8d88-a7e498f1274c",
  "objectKey": "uploads/15974070-fb38-4ba4-8d88-a7e498f1274c/invoice.pdf",
  "uploadUrl": "https://bucket.s3.us-east-1.amazonaws.com/uploads/...signed...",
  "expiresAt": "2026-12-21T16:20:00Z"
}
```

The frontend stores the upload URL only for the current upload. It should not treat it as a permanent resource URL.

### 10. Browser uploads directly to S3

```bash
curl -X PUT \
  -H 'Content-Type: application/pdf' \
  --data-binary @invoice.pdf \
  '<presigned-upload-url>'
```

For the React application, this is performed with `XMLHttpRequest` so upload progress can be reported.

The ingest bucket CORS policy must allow:

- Method: `PUT`
- Origin: the exact frontend origin
- Header: `Content-Type`

### 11. S3 event starts processing

After S3 accepts the object, `ObjectCreated:*` invokes the processor Lambda. The Lambda:

1. Reads the `documentId` from `uploads/<documentId>/<file>`.
2. Conditionally changes `PENDING` to `PROCESSING`.
3. Generates the thumbnail or PDF metadata.
4. Writes output to the processed bucket.
5. Changes the record to `COMPLETED` or `FAILED`.

## Floci and AWS configuration

The presigner can use a browser-accessible endpoint separate from the backend's internal endpoint:

```yaml
endpoint: ${AWS_ENDPOINT_URL:}
presign-endpoint: ${AWS_PRESIGN_ENDPOINT_URL:${AWS_ENDPOINT_URL:}}
```

Local Floci:

```text
AWS_ENDPOINT_URL=http://localhost:4566
AWS_PRESIGN_ENDPOINT_URL=http://localhost:4566
```

The local S3 configuration enables path-style access only when an endpoint override exists:

```java
builder.endpointOverride(URI.create(presignEndpoint))
       .serviceConfiguration(S3Configuration.builder()
               .pathStyleAccessEnabled(true)
               .build());
```

Real AWS:

```text
AWS_ENDPOINT_URL=
AWS_PRESIGN_ENDPOINT_URL=
```

With no endpoint override, AWS SDK defaults are used, including normal virtual-hosted-style S3 URLs.

## Security and correctness considerations

### Presigned URL is not authentication

A presigned URL grants temporary access to the exact signed request. Treat it like a bearer capability. Do not log the
full URL, place it in analytics, or keep it longer than needed.

### IAM permissions still apply

The URL cannot exceed the permissions of the credentials that created it. In production, the signer role should have
the minimum required `s3:PutObject` permission on a constrained ingest prefix.

### Client metadata is untrusted

`sizeBytes` and `contentType` are validated, but a malicious client can still lie. Current controls are a 25 MB
application limit and the signed request shape. Production hardening can add:

- Post-upload validation by Lambda.
- S3 Object Lambda or antivirus scanning.
- Bucket lifecycle cleanup for abandoned uploads.
- Request authentication and rate limiting.
- User/tenant ownership in the key and DynamoDB record.

### Content-Length limitation

The presigned request includes the declared content length. Some browser flows can still be affected by signed-header or
CORS differences. Production clients should send the exact content type and let the browser calculate the body length.

### PENDING records can be abandoned

Generating a URL does not prove that the browser completed the PUT. A client can close the tab, and the record remains
`PENDING`. Production systems should add an expiry timestamp plus cleanup of stale pending records.

### Signing then database write is not transactional

If DynamoDB saving fails, the method currently returns an error and the signed URL is not delivered to the browser. No
application-visible pending record is created, but the signing operation itself has no S3 side effect.

## Failure scenarios

| Scenario | Expected behavior |
|---|---|
| Missing `fileName` | `400` RFC 7807 validation error |
| Unsupported MIME type | `400 Invalid document` |
| Size is zero, negative, or over 25 MB | `400` validation/business error |
| URL expires before upload | S3 rejects the PUT; client requests a new URL |
| Browser origin is not allowed | S3 CORS blocks the browser request |
| DynamoDB is unavailable | API returns an AWS storage error and no URL is delivered |
| Client changes signed content type | S3 signature validation may reject the upload |
| Upload succeeds but Lambda has not run yet | Record remains `PENDING` until the event transition |
| Lambda crashes before completion | Record may remain `PROCESSING`; production should add recovery/lease handling |

## Manual verification

Start Floci, apply local infrastructure, and run the API:

```bash
make floci-start
make phase3-build
make phase1-apply
make phase2-run
```

Request a URL:

```bash
curl -sS -H 'Content-Type: application/json' \
  -d '{"fileName":"invoice.pdf","contentType":"application/pdf","sizeBytes":12}' \
  http://localhost:8099/api/v1/documents/upload-url | jq
```

Expected result:

- HTTP 201.
- A generated `documentId`.
- A key beginning with `uploads/<documentId>/`.
- A 15-minute presigned URL.
- A DynamoDB item with `PENDING` status.

## Scenario-based interview questions and answers

### 1. Why use a presigned URL instead of uploading through Spring Boot?

Direct upload avoids routing large payloads through API memory, bandwidth, request timeouts, and autoscaling
capacity. Spring Boot remains the control plane for validation and state, while S3 handles the data plane.

### 2. What is actually signed in an S3 presigned URL?

The canonical HTTP request and relevant headers, bucket/key, query parameters, credentials scope, region, service,
timestamp, and expiry window are hashed. The signer credential produces an HMAC-based signature. S3 recreates the
canonical request and verifies it when the client sends the PUT.

### 3. Can a presigned URL be restricted to 10 MB?

Not directly for this URL design. A signed `content-length` constrains the exact request generated by the application,
but the server must still validate the business limit and use post-upload verification. Other production controls
include S3 POST policies with conditions, quotas, and Lambda scanning.

### 4. Why generate the object key on the server?

Server-side key generation prevents collisions, path abuse, overwriting predictable user files, and arbitrary bucket
layout choices. Embedding the document UUID also gives the Lambda a correlation key.

### 5. What happens if the client requests two URLs for the same file?

The current endpoint creates two UUIDs and two pending records; they represent independent uploads. In a product with
idempotent upload initiation, add an idempotency key or client request token and a conditional DynamoDB item.

### 6. Should the presigned URL last for hours?

Usually no. Short lifetimes limit accidental disclosure. Fifteen minutes is appropriate for a direct browser upload;
large or interrupted transfers may justify longer lifetimes, multipart uploads, or renewal.

### 7. Is the URL secure if someone copies it?

The URL is a bearer capability. Anyone with it can attempt the signed operation until expiry, subject to IAM and request
headers. Short expiry, HTTPS, no logging, and request authentication help reduce exposure.

### 8. Why include `contentType` in the signed request?

It constrains the signed operation and allows S3 to store the correct metadata. The client must send a compatible
`Content-Type`; a mismatch can invalidate the signature or produce unexpected metadata.

### 9. Why save `PENDING` before returning the URL?

The processor may run immediately after the S3 event. The DynamoDB record must exist before upload so the Lambda can
transition state and avoid relying only on S3 event fields.

### 10. How do you handle uploads that never complete?

Add an `expiresAt` or TTL to the pending record, then periodically find stale `PENDING` items and mark them expired or
delete them. S3 lifecycle rules should clean incomplete multipart uploads and unprocessed abandoned objects.

### 11. How would you support a 500 MB file?

Use S3 multipart upload with presigned part URLs, enforce per-part and aggregate constraints, track upload ID state,
and complete/abort multipart uploads explicitly. A single presigned PUT is better suited to smaller files such as this
demo's 25 MB limit.

### 12. How do you test presigning without AWS?

Mock `S3Presigner` and verify the exact `PutObjectRequest` arguments, signed duration, persisted pending record, and
normalized key. Integration tests can use Floci for the full signed-upload path.

### 13. How do Floci and AWS differ here?

Floci uses an endpoint override and path-style S3 URLs. AWS uses normal SDK endpoint resolution and virtual-hosted-style
URLs. Application logic stays the same.

### 14. What if S3 upload succeeds but DynamoDB is missing the record?

In this design, the record is saved before the URL is returned, so normal flow avoids that race. For stronger
guarantees, use reconciliation: periodically inspect recent S3 objects and recreate or flag orphaned records.

### 15. What if the presigned URL is generated but the browser never receives the response?

The pending record may exist and later expire or be cleaned up. The client should have an idempotent initiation token so
retries return the same pending upload rather than create unlimited abandoned records.

### 16. How does this approach scale?

The API handles only lightweight metadata requests. S3 scales the upload data plane, Lambda scales processing, and
DynamoDB on-demand capacity stores state. The main scaling protections are request rate limits, IAM scope, timeout
tuning, and idempotent processors.

### 17. Why use DynamoDB instead of a relational database?

DynamoDB provides a simple key lookup by `documentId`, serverless scaling, and no database connection pool at Lambda
scale. A relational database may be preferable for complex queries, transactions, or reporting requirements.

### 18. Can a presigned URL upload to the wrong bucket?

The bucket and key are part of the signed canonical request. The client cannot change them without invalidating the
signature. IAM controls on the signing principal provide a second boundary.

### 19. Why not expose AWS credentials to the frontend?

Browser credentials would allow far more capability, be difficult to rotate/revoke per request, and risk exposing
permissions across the entire application. Presigned URLs delegate one narrowly scoped, short-lived operation.

### 20. How would you add authentication and authorization?

Authenticate the caller before the endpoint, derive tenant/user identity from the trusted token, prefix S3 keys with
the tenant, save ownership in DynamoDB, rate-limit by principal, and authorize list/detail/delete operations against
that ownership.

---

# Topic 2: Multipart Upload

## Why multipart upload is required

A single presigned `PUT` is simple and reliable for small files, but it is a single network operation. If a large upload
fails near the end, the client must upload the entire file again. Multipart upload solves this by splitting one object
into independently retryable parts.

Multipart upload is appropriate when:

- Files are large enough that a single request is operationally risky.
- Mobile or remote users have unstable connections.
- Parallel uploads are needed to reduce wall-clock transfer time.
- A transfer must be paused and resumed.
- The application needs a controlled 25 MB, 100 MB, GB, or TB upload workflow.
- Browser memory constraints make one in-memory request undesirable.

S3 multipart upload supports an object up to 5 TB, at most 10,000 parts, and a part size between 5 MiB and 5 GiB, except
that the last part may be smaller than 5 MiB. A typical choice is 8 MiB to 64 MiB per part depending on file size,
network latency, memory, and retry cost.

## Single PUT versus multipart

| Concern | Single presigned PUT | Multipart upload |
|---|---|---|
| Best fit | Smaller documents and simple workflows | Large files and unreliable networks |
| Retry unit | Entire object | Only the failed part |
| Parallelism | One stream | Multiple parts can upload concurrently |
| Resume after refresh/network loss | Usually restart | Resume from completed part numbers |
| Backend state | Minimal pending document record | Upload ID, expected parts, completion state |
| Complexity | Low | Medium to high |
| Maximum object | S3 single PUT is limited to 5 GiB | Up to 5 TiB with 10,000 parts |
| Failure cleanup | Abort request or delete final object | Explicit multipart abort and lifecycle cleanup |

The current project supports files up to 25 MB, so a single presigned PUT is intentionally adequate. Multipart is a
production extension for larger or less reliable uploads; it should not be added only because the API is “more
advanced.”

## How multipart upload works

S3 assembles a final object only after the client explicitly completes the multipart upload. Individual uploaded parts
are temporary S3 state and are not visible as the final object.

```mermaid
sequenceDiagram
    participant B as Browser
    participant A as Backend API
    participant D as DynamoDB
    participant S as S3

    B->>A: POST multipart initiation with file metadata
    A->>A: Validate type, size, ownership, idempotency key
    A->>S: CreateMultipartUpload
    S-->>A: uploadId
    A->>D: Save multipart session
    A->>S: Presign UploadPart requests
    S-->>A: Part URLs and part sizes
    A-->>B: uploadId, part plan, URLs, expiry

    par Upload parts
        B->>S: PUT part 1 + part-1 URL
        S-->>B: ETag 1
        B->>S: PUT part 2 + part-2 URL
        S-->>B: ETag 2
        B->>S: PUT part N + part-N URL
        S-->>B: ETag N
    end

    B->>A: POST completion with partNumber + ETag list
    A->>S: CompleteMultipartUpload
    S-->>A: Final object ETag/location
    A->>D: Mark document PENDING and finalized
    A-->>B: Accepted/completed
    S->>A: ObjectCreated event
```

## Proposed API shape

A production multipart extension can be added as separate endpoints so the existing small-file API remains simple.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/documents/multipart` | Validate metadata, create S3 upload ID, return upload session |
| `POST` | `/api/v1/documents/{id}/multipart/part-urls` | Presign additional part ranges for an active session |
| `POST` | `/api/v1/documents/{id}/multipart/complete` | Submit ordered part numbers/ETags and assemble the object |
| `DELETE` | `/api/v1/documents/{id}/multipart` | Abort and invalidate an incomplete session |

Example initiation request:

```json
{
  "fileName": "training-recording.mp4",
  "contentType": "video/mp4",
  "sizeBytes": 4294967296,
  "partSizeBytes": 33554432,
  "idempotencyKey": "client-upload-8d21"
}
```

Example initiation response:

```json
{
  "documentId": "6be2bb8c-8d0b-4e77-a6b3-1cbe813ca0f2",
  "uploadId": "2~example-upload-id",
  "objectKey": "uploads/6be2bb8c-8d0b-4e77-a6b3-1cbe813ca0f2/training-recording.mp4",
  "partSizeBytes": 33554432,
  "partCount": 128,
  "parts": [
    {
      "partNumber": 1,
      "offset": 0,
      "length": 33554432,
      "uploadUrl": "https://signed-part-url-1",
      "expiresAt": "2026-12-21T16:20:00Z"
    }
  ]
}
```

Generating all URLs for 10,000 parts would make one response very large. For large plans, return a limited batch and let
the client request more part URLs as needed.

## Step-by-step implementation

### 1. Validate the complete object

Validate:

- Authenticated user or tenant.
- Allowed content type.
- Minimum and maximum file size.
- Expected part size and part count.
- At most 10,000 parts.
- Idempotency key uniqueness.
- Per-user or per-tenant concurrent upload quota.

An example count calculation is:

```text
partCount = ceil(sizeBytes / partSizeBytes)
```

Reject a plan when `partCount > 10000`.

### 2. Create the multipart upload

The backend calls S3:

```java
CreateMultipartUploadRequest request = CreateMultipartUploadRequest.builder()
        .bucket(bucket)
        .key(objectKey)
        .contentType(contentType)
        .metadata(Map.of(
                "document-id", documentId,
                "tenant-id", tenantId))
        .build();

String uploadId = s3Client.createMultipartUpload(request).uploadId();
```

S3 returns an `uploadId`. It identifies the temporary multipart session and must be included in every UploadPart and
completion request.

### 3. Persist session state

Store a DynamoDB session record containing:

- `documentId`
- `tenantId` and owner
- `uploadId`
- `bucket` and `objectKey`
- Expected file size and MIME type
- Expected part count and part size
- Session state: `INITIATED`, `UPLOADING`, `COMPLETED`, `ABORTED`, `EXPIRED`
- URL expiry
- Created/updated timestamps
- Idempotency key
- Optional completed part numbers and checksums

The upload ID is not a secret, but it should be exposed only to the authorized owner because it is operational
capability metadata for that upload session.

### 4. Presign each UploadPart operation

```java
UploadPartRequest uploadPart = UploadPartRequest.builder()
        .bucket(bucket)
        .key(objectKey)
        .uploadId(uploadId)
        .partNumber(partNumber)
        .contentLength(partLength)
        .build();

UploadPartPresignRequest request = UploadPartPresignRequest.builder()
        .signatureDuration(Duration.ofMinutes(15))
        .uploadPartRequest(uploadPart)
        .build();

String url = presigner.presignUploadPart(request).url().toString();
```

Every part number is unique and determines final object order. Part 10 always appears after part 9 when S3 assembles
the object; completion therefore requires the list sorted by `partNumber`.

### 5. Client uploads parts

For each planned byte range, the browser:

1. Reads only that part from the file using `Blob.slice`.
2. Sends `PUT <part URL>`.
3. Captures the `ETag` response header.
4. Records `partNumber`, `ETag`, and optionally a checksum.
5. Retries only the failed part with backoff.

Uploads can be concurrent:

```text
parallelism = min(4, remainingParts)
```

Too much concurrency can overload a mobile device or consume excessive bandwidth; too little reduces throughput.

### 6. Preserve the ETag safely

Each UploadPart response includes an `ETag`. S3 requires the exact part ETag during `CompleteMultipartUpload`.

The client sends:

```json
{
  "parts": [
    { "partNumber": 1, "eTag": "\"abc123\"" },
    { "partNumber": 2, "eTag": "\"def456\"" }
  ]
}
```

The server should not blindly trust the list. Verify:

- Every expected part number is present exactly once.
- Part numbers are in the valid range.
- No unknown part numbers are supplied.
- ETags are present and reasonably bounded.
- The session belongs to the authenticated owner.
- The session is not completed, aborted, or expired.

### 7. Resume or regenerate expired URLs

A document can be resumed if the server stores the multipart session and completed progress. If presigned part URLs
expire, the server generates new URLs for the same `uploadId`; it does not restart the multipart upload.

If the backend does not trust client-reported progress, call `ListParts` using the `uploadId` before allowing completion
or resumption:

```java
ListPartsResponse response = s3Client.listParts(ListPartsRequest.builder()
        .bucket(bucket)
        .key(objectKey)
        .uploadId(uploadId)
        .build());
```

`ListParts` is authoritative for parts S3 currently stores.

### 8. Complete the multipart upload

```java
CompletedPart part1 = CompletedPart.builder()
        .partNumber(1)
        .eTag(etag1)
        .build();

CompleteMultipartUploadRequest request =
        CompleteMultipartUploadRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .uploadId(uploadId)
                .multipartUpload(CompletedMultipartUpload.builder()
                        .parts(sortedParts)
                        .build())
                .build();

s3Client.completeMultipartUpload(request);
```

S3 validates the part list and assembles the final object. Only after successful completion should the system publish
the document as ready for processing or set status to `PENDING` for the existing Lambda workflow.

### 9. Handle completion retries idempotently

S3 completion may take time. A client timeout does not prove failure. Store transition state before or around
completion and:

- Retry `CompleteMultipartUpload` safely where supported by the existing state.
- Or reconcile using S3 `HeadObject`.
- Avoid creating a second `uploadId` for the same client idempotency key.

If the application receives another completion request after DynamoDB is `COMPLETED`, return the existing successful
result instead of assembling another multipart upload.

### 10. Abort abandoned uploads

```java
s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
        .bucket(bucket)
        .key(objectKey)
        .uploadId(uploadId)
        .build());
```

Aborted or failed uploads must not remain billable multipart data indefinitely. Configure an S3 lifecycle rule:

```text
Abort incomplete multipart uploads after 1–7 days.
```

The exact value depends on how long the product permits resumption.

## Gradle dependencies for multipart upload

Multipart operations are already included in `software.amazon.awssdk:s3`; no separate multipart package is required.

```groovy
implementation platform('software.amazon.awssdk:bom:2.31.50')
implementation 'software.amazon.awssdk:s3'
implementation 'software.amazon.awssdk:dynamodb-enhanced'
implementation 'org.springframework.boot:spring-boot-starter-validation'
```

`software.amazon.awssdk:s3` includes:

- `CreateMultipartUploadRequest`
- `UploadPartRequest`
- `UploadPartPresignRequest`
- `ListPartsRequest`
- `CompleteMultipartUploadRequest`
- `AbortMultipartUploadRequest`

## Error handling

| Failure | Handling |
|---|---|
| One part upload fails | Retry only that part with the same or newly presigned URL |
| Part URL expires | Presign that part again for the same `uploadId` |
| Browser closes | Keep session until expiry, then allow resume or abort |
| Part ETag is missing | Reject completion as `400` |
| Wrong number of parts | Return `409` incomplete upload state |
| S3 completion reports invalid part | Reconcile with `ListParts` and correct the list |
| Completion timeout | Do not assume failure; call `HeadObject`/inspect S3 state before retry |
| Session ownership mismatch | Return `403` or `404`; do not reveal upload existence |
| Multipart is abandoned | Abort immediately or use lifecycle cleanup |

## Consistency and idempotency

Use an idempotency key per logical client upload:

```text
tenantId + ":" + clientUploadId
```

Protect it with a DynamoDB conditional put:

```text
attribute_not_exists(idempotencyKey)
```

This prevents duplicate initiation requests from producing many multipart sessions. Completion must also be
idempotent: repeated requests should return the existing completed result after the first success.

## Business use cases

### 1. Video and audio uploads

Training, surveillance, creator content, meeting recordings, and media ingestion commonly create GB-scale files.
Multipart enables parallel upload and retries without restarting the recording transfer.

### 2. Medical imaging and DICOM archives

Large imaging sets and research datasets need reliable transfer over hospital or remote networks. Multipart reduces
retry cost and supports resumable work.

### 3. Backup and archival

Database, filesystem, and compliance backups often contain large encrypted archives. Multipart provides deterministic
part retries and faster delivery across high-latency networks.

### 4. Data and ML pipelines

Model weights, training datasets, Parquet batches, and scientific files often exceed single-request comfort limits.
Parts can be uploaded concurrently and later validated before pipeline triggers.

### 5. Enterprise mobile applications

A mobile connection can switch between Wi-Fi and cellular or be interrupted by app backgrounding. Multipart permits
resume from completed parts instead of asking a field user to upload again.

### 6. Migration tooling

On-premises-to-cloud migration agents split files into parts, throttle concurrency, and resume after maintenance or
network interruption.

### 7. Large product imports

CSV, ZIP, CAD, BIM, and geospatial files can be large enough that browser/API timeouts become likely. Multipart
separates transfer from the backend's processing workload.

## Cost and operational considerations

- Incomplete multipart parts consume storage and can increase cost until aborted or expired.
- More parts mean more API requests and more coordination overhead.
- Very large part sizes reduce request count but increase retry cost.
- Very small part sizes can hit the 10,000-part limit and create inefficient request volume.
- Parallelism should adapt to network conditions and client hardware.
- Lifecycle rules should be mandatory for all buckets accepting multipart upload.

## When multipart is unnecessary

Do not use multipart by default when:

- Files are consistently below a few tens of MB.
- Upload duration is short and easy to retry.
- Browser/client complexity must remain minimal.
- The product does not need pause/resume.
- The current 25 MB document platform works acceptably with one presigned PUT.

For this repository, a threshold-based approach is reasonable: retain the existing single PUT flow below 25 MB and
introduce multipart only for explicitly supported larger workloads.

## Scenario-based interview questions and answers

### 1. Why is multipart upload required if S3 already supports a single presigned URL?

A single PUT is one failure domain. For large files on unstable networks, a late failure requires the entire transfer
again. Multipart limits retries to individual parts, supports parallelism, and allows resumable sessions.

### 2. What is the purpose of the S3 upload ID?

It identifies the temporary multipart session. The client and backend must include it when uploading, listing,
completing, or aborting parts for the same bucket and key.

### 3. Why can't part ETags be ignored?

S3 needs the exact ordered `partNumber` and `ETag` pairs to identify which uploaded parts form the final object.

### 4. Must every part be at least 5 MiB?

Every non-final part must meet S3's minimum size. The final part may be smaller. The configured part size must still be
large enough to keep the total part count under 10,000.

### 5. How do you support resume after a browser refresh?

Persist `uploadId`, object key, part plan, session expiry, and completed ETags. On resume, authorize the user, query
`ListParts`, regenerate expired URLs, and continue only missing parts.

### 6. How do you prevent a user from completing another user's upload?

Require authentication, derive ownership server-side, verify the session's tenant/user before issuing URLs or
completing, avoid trusting client-provided bucket/key values, and use scoped S3 keys.

### 7. What happens if the client calls completion twice?

The backend should check idempotent session state and return the previous result. If completion uncertainty remains,
reconcile with the S3 object state rather than starting a new upload.

### 8. Can the backend upload the parts itself?

It can, but that loses the main direct-to-S3 benefit. The usual design signs part operations and lets the browser upload
bytes directly, so backend memory and bandwidth remain independent of file size.

### 9. How do you cap concurrent uploads?

Track concurrent initiated sessions per user/tenant in DynamoDB or a rate limiter, return `429` when quotas are
exceeded, and abort stale sessions. Client concurrency should also be bounded, for example four parts at once.

### 10. How do multipart ETags differ from a final checksum?

Traditional S3 multipart final ETags often encode a digest of part digests and are not a simple MD5 of the assembled
file. If integrity is a business requirement, explicitly define and verify a SHA-256 or supported S3 checksum rather
than relying on ETag semantics.

### 11. How would you implement malware scanning?

Complete the upload into a quarantine prefix/bucket, trigger scanning, and move or promote the object only after a
clean result. Do not expose an unscanned file through the processed URL.

### 12. How do you prevent orphaned multipart data?

Combine short session expiry, explicit abort on cancellation, periodic expired-session cleanup, and the S3
`AbortIncompleteMultipartUpload` lifecycle rule.

### 13. What if completion succeeds but the API response is lost?

This is an ambiguous outcome. On retry, inspect durable session state and `HeadObject`; if the final key exists and
matches expected metadata, return success rather than repeating destructive work.

### 14. Can a client choose arbitrary part URLs?

No. The backend signs each exact operation for the expected bucket, key, upload ID, and part number. A modified URL
invalidates the signature.

### 15. How do you choose part size?

Balance request overhead, retry cost, memory, and the 10,000-part maximum. Larger parts reduce coordination overhead
but cost more to retry. The client/server should calculate a plan from object size rather than hard-code a size that
could exceed 10,000 parts.

### 16. When should the document become `PENDING`?

For an upload workflow, the temporary session can be `UPLOADING` first and become `PENDING` only after
`CompleteMultipartUpload` succeeds. This prevents the processor from acting on an incomplete object.

### 17. What happens if a client uploads a part with the same number twice?

S3 replaces that part number's data for the active multipart session. The newest successful ETag is the one supplied
at completion.

### 18. Does multipart upload guarantee exactly-once processing?

No. Multipart provides reliable object transfer, not exactly-once Lambda execution. Processing still requires a
conditional DynamoDB state transition and idempotent output.

### 19. Why would you not return 10,000 presigned URLs at once?

It creates a large response, consumes signing time, risks many URLs expiring before use, and increases exposure if the
response is leaked. Return and refresh URL batches.

### 20. How would you migrate the current 25 MB design to multipart?

Keep the existing endpoint for small files, add a size threshold, introduce multipart session records and endpoints,
update the UI to slice/parallel-upload parts, preserve idempotency, add list/resume/abort flows, enforce lifecycle
cleanup, and maintain the same final S3 key contract so the Lambda remains unchanged.
