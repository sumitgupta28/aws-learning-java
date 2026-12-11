# AWS CDN Demo

A complete local demo of browser-to-S3 image uploads using presigned URLs and CDN-style delivery. Floci emulates AWS S3 on port `4566`; the React consumer reads CDN URLs returned by the Spring Boot backend.

## Decision: problem / alternatives / chosen approach

- **Problem:** Uploading large browser files through an application server adds bandwidth, memory, and availability
  risk.
- **Alternatives:** Proxy every upload through Spring Boot, or make the bucket directly public.
- **Chosen approach:** Issue short-lived presigned PUT URLs for direct browser-to-S3 uploads, keep registration in the
  API, and serve registered objects through a local CDN proxy with origin-style caching.

```mermaid
flowchart LR
    UI[Single React app :5173] -->|/uploader POST presigned request| B[Spring Boot :8080]
    B -->|2 5-minute PUT URL| UI
    UI -->|3 PUT image| S[(Floci S3 media-bucket)]
    UI -->|4 Register key| B
    UI -->|/consumer GET image records| B
    B -->|cdnUrl| UI
    UI -->|GET image| CDN[Local CDN :4567]
    CDN --> S
```

## Services

| Component | Address |
|---|---|
| Floci S3 emulator | http://localhost:4566 |
| Spring Boot API | http://localhost:8080 |
| React app (`/uploader` and `/consumer`) | http://localhost:5173 |
| Local Floci CDN | http://localhost:4567 |
| Floci S3 endpoint | http://localhost:4566 |

## Prerequisites

- Docker with Docker Compose
- Java 21
- Gradle 9+ (wrapper included)
- Node.js 20+

## Start locally

From the `aws-cdn-demo` directory:

```bash
cd aws-cdn-demo
docker compose up -d
```

Start the backend:

```bash
cd backend
./gradlew bootRun
```

Start the React app:

```bash
cd frontend
npm install
npm run dev
```

Open:

- Uploader: http://localhost:5173/uploader
- Consumer gallery: http://localhost:5173/consumer

## API examples

Create a presigned upload:

```bash
curl -i -X POST http://localhost:8080/api/presigned-upload \
  -H 'Content-Type: application/json' \
  -d '{"filename":"cat.jpg","contentType":"image/jpeg"}'
```

Upload raw bytes directly to the returned `uploadUrl`:

```bash
curl -i -X PUT '<uploadUrl>' \
  -H 'Content-Type: image/jpeg' \
  -H 'Cache-Control: public, max-age=31536000, immutable' \
  --data-binary '@cat.jpg'
```

Register the key:

```bash
curl -i -X POST http://localhost:8080/api/images \
  -H 'Content-Type: application/json' \
  -d '{"key":"uploads/<key>.jpg","title":"My cat"}'
```

List registered images:

```bash
curl -i http://localhost:8080/api/images
```

## Verify the object in Floci

```bash
aws --endpoint-url http://localhost:4566 s3 ls s3://media-bucket/uploads/
aws --endpoint-url http://localhost:4566 s3api get-object-attributes \
  --bucket media-bucket --key '<key>' --object-attributes ETag
```

Open the local CDN URL:

```text
http://localhost:4567/uploads/<key>
```

The Nginx CDN proxy serves objects from Floci S3 and adds cache headers. It exposes `X-CDN-Cache: MISS` on the first request and `X-CDN-Cache: HIT` when Nginx serves it from cache.

## Configuration

Backend settings:

```yaml
app:
  s3:
    bucket: media-bucket
    endpoint: http://localhost:4566
  cdn:
    base-url: http://localhost:4567
```

Environment overrides:

```bash
AWS_S3_ENDPOINT=http://localhost:4566
CDN_BASE_URL=http://localhost:4567
```

## Switching to real AWS S3 and CloudFront

The repository includes Terraform for a private S3 origin with CloudFront Origin Access Control:

```bash
cd aws-cdn-demo/infra
terraform init
terraform apply -var='bucket_name=your-unique-media-bucket'
terraform output cloudfront_url
```

Then configure the backend with the Terraform output and AWS credentials:

```bash
cd ../backend
export AWS_S3_ENDPOINT=
export CDN_BASE_URL=https://<cloudfront-domain>
./gradlew bootRun
```

When `AWS_S3_ENDPOINT` is empty, the backend uses the AWS default credential provider chain and virtual-hosted S3 addressing. When it is set to Floci, it uses `test/test` credentials and path-style addressing.

1. Create an S3 bucket and upload objects with immutable cache metadata.
2. Create a CloudFront distribution with an Origin Access Control (OAC), not an Origin Access Identity (OAI).
3. Attach an origin request/policy that serves public objects while keeping the bucket private.
4. Add the CloudFront distribution hostname to `CDN_BASE_URL`:

```bash
CDN_BASE_URL=https://d111111abcdef8.cloudfront.net ./gradlew bootRun
```

5. Set `app.s3.endpoint` empty or use AWS credentials/IAM in the AWS environment instead of local `test/test` credentials:

```bash
AWS_S3_ENDPOINT= CDN_BASE_URL=https://d111111abcdef8.cloudfront.net ./gradlew bootRun
```

For production, replace the static `test/test` credential provider with the AWS default credential provider chain (`DefaultCredentialsProvider`) and ensure the application IAM role permits `s3:PutObject` on the media bucket. Bucket policy should allow CloudFront OAC access but block direct public S3 access.

## Troubleshooting browser upload CORS

If the uploader reports `Failed to fetch`, verify the bucket CORS configuration:

```bash
docker compose run --rm --no-deps bucket-init
curl -i -X OPTIONS http://localhost:4566/media-bucket/test.jpg \
  -H 'Origin: http://localhost:5173' \
  -H 'Access-Control-Request-Method: PUT' \
  -H 'Access-Control-Request-Headers: content-type,cache-control'
```

The preflight response should include `Access-Control-Allow-Origin: http://localhost:5173` and
`Access-Control-Allow-Methods: GET, PUT, HEAD`. Then refresh the React app and retry the upload.

## Stop and reset

```bash
docker compose down -v
```

Stopping with `-v` removes Floci state. The bucket initializer recreates `media-bucket` on the next start.
