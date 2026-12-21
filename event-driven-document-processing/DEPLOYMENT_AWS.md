# AWS Production Deployment & Validation

Phase 5 deploys the shared document infrastructure to real AWS and adds CloudFront Origin Access Control (OAC),
CloudWatch observability, and optional Route 53/ACM wiring. It reuses the same S3, DynamoDB, SQS, IAM, and Lambda
modules as the local Floci environment.

## Decision: problem / alternatives / chosen approach

- **Problem:** The processed bucket must remain private while browser-visible assets, alarms, and optional custom
  domains still use production AWS patterns.
- **Alternatives:** Make processed objects public, use a separate AWS-only stack, or proxy all assets through Spring.
- **Chosen approach:** CloudFront accesses the private bucket through OAC with SigV4. Shared modules create the
  data-plane resources, while `infra/envs/aws` layers only production delivery and observability concerns.

```mermaid
flowchart LR
    Client[Browser] --> API[Deployed Spring Boot API]
    Client -->|Presigned PUT| Ingest[(Private ingest bucket)]
    Ingest --> Lambda[Java processor Lambda]
    Lambda --> Processed[(Private processed bucket)]
    Lambda --> DDB[(Documents table)]
    Lambda -. failures .-> DLQ[SQS DLQ]
    Client -->|HTTPS object URL| CF[CloudFront OAC]
    CF --> Processed
    DNS[Optional Route 53] --> CF
    Lambda --> CW[CloudWatch dashboard and alarms]
    DDB --> CW
    DLQ --> CW
```

## Layout

| Path | Purpose |
|---|---|
| `infra/modules/storage` | Ingest/processed buckets, public-access blocks, CORS, documents table |
| `infra/modules/messaging` | Processor dead-letter queue |
| `infra/modules/compute` | Least-privilege IAM role, Java 21 Lambda, S3 notification, retry configuration |
| `infra/envs/local` | Floci endpoint overrides and Phase 1 local resource wiring |
| `infra/envs/aws` | Standard AWS provider, CloudFront OAC, monitoring, optional DNS |

## Prerequisites

- Java 21 and the completed Phase 3 processor.
- Terraform 1.15+, AWS CLI, `jq`, and an AWS identity able to create the listed resources.
- A deployed Spring Boot API and frontend endpoint.
- For a custom domain: an issued ACM certificate in `us-east-1`, regardless of the application region.

Confirm the target account:

```bash
aws sts get-caller-identity
```

## Prepare

Run all commands from `event-driven-document-processing/`.

```bash
make phase3-build
cd infra/envs/aws
cp terraform.tfvars.example terraform.tfvars
```

Populate at least:

```hcl
aws_region      = "us-east-1"
environment     = "prod"
frontend_origin = "https://app.example.com"
```

For a custom domain, also set `domain_name`, `hosted_zone_name`, and an issued `us-east-1`
`acm_certificate_arn`. Leave all three optional values empty to use the generated `cloudfront.net` hostname.
`alert_email` may be set to create an SNS alarm subscription; AWS sends a confirmation email.

Never commit `terraform.tfvars`, plans, state, or credentials.

## Validate and deploy

```bash
cd ../..
make infra-validate
make phase5-plan
cd infra/envs/aws
terraform show tfplan
terraform apply tfplan
```

Review the plan specifically for:

- No unexpected destroy actions.
- CloudFront OAC has `signing_behavior = "always"` and `signing_protocol = "sigv4"`.
- The processed-bucket policy grants only CloudFront `s3:GetObject` with the exact distribution ARN.
- Ingest and processed buckets block public access.
- Ingest CORS allows only `PUT` from `frontend_origin`.
- Lambda permissions are scoped to the ingest bucket, processed bucket, documents table, DLQ, and logs.
- CloudWatch alarms and the dashboard are present.
- Route 53 is created only when `domain_name` is configured.

After apply, record:

```bash
terraform output
```

## Application configuration

The backend uses real AWS defaults when `AWS_ENDPOINT_URL` and `AWS_PRESIGN_ENDPOINT_URL` are unset.

```bash
AWS_REGION=<aws_region>
DOCUMENT_INGEST_BUCKET=<ingest_bucket_name>
DOCUMENT_PROCESSED_BUCKET=<processed_bucket_name>
DOCUMENT_TABLE_NAME=<dynamodb_table_name>
CORS_ALLOWED_ORIGINS=<frontend_origin>
```

Build the frontend with the deployed backend URL:

```bash
cd ../../../frontend
VITE_API_BASE_URL=https://api.example.com npm run build
```

The Phase 4 UI asks the backend for temporary processed URLs from presigned S3 GETs. If production delivery is intended
to use CloudFront URLs instead, add a documented backend CloudFront URL mapper before configuring that flow; no such
mapping is implemented in Phase 2.

## Verify

### Infrastructure and access

```bash
aws s3api get-public-access-block --bucket <processed_bucket_name>
aws cloudfront get-distribution --id <cloudfront_distribution_id> \
  | jq '.Distribution.DistributionConfig.Origins.Items[0].OriginAccessControlId'
```

Expected result: all public-access block flags are `true`, and the distribution references an OAC. Direct S3 access to a
processed key should return `403`.

### API and processing

```bash
curl -fsS <backend-url>/actuator/health | jq

curl -fsS -H 'Content-Type: application/json' \
  -d '{"fileName":"sample.png","contentType":"image/png","sizeBytes":1234}' \
  <backend-url>/api/v1/documents/upload-url | tee upload-response.json
```

Upload the exact bytes with the returned URL and `Content-Type: image/png`:

```bash
curl -X PUT -H 'Content-Type: image/png' \
  --data-binary @sample.png \
  "$(jq -r .uploadUrl upload-response.json)"
```

Then poll:

```bash
curl -fsS <backend-url>/api/v1/documents | jq
```

Expected result: `PENDING` transitions to `COMPLETED`, with `processedKey`, `thumbnailKey`, metadata, and updated
timestamps. Repeat with a PDF to verify page count and text metadata.

### CloudFront delivery

```bash
curl -I "https://<cloudfront_domain_name>/<thumbnailKey>"
```

Use the custom domain output when Route 53 is configured. Accessing the same processed key directly from S3 should
remain forbidden.

### Failure and observability

Upload a corrupt image or encrypted PDF. Expected results:

- DynamoDB status becomes `FAILED` with `errorMessage`.
- Lambda retries according to the configured event-invoke setting.
- The exhausted event lands in the SQS DLQ.
- `edp-<environment>-dlq-visible-messages` can transition to `ALARM`.
- Structured Lambda logs contain `documentId`, `bucket`, `key`, `processingTimeMs`, and `status`.

Open `cloudwatch_dashboard_url` and inspect Lambda, SQS, and DynamoDB widgets.

## Reset and teardown

Delete or empty application objects before destroying:

```bash
aws s3 rm s3://<ingest_bucket_name> --recursive
aws s3 rm s3://<processed_bucket_name> --recursive
cd infra/envs/aws
terraform destroy
```

The production buckets use `force_destroy = false`, so deletion intentionally fails while objects remain. DynamoDB
point-in-time recovery is enabled, and production state should be backed up/exported before destructive teardown.

## Known gaps

- Phase 5 infrastructure does not host the Spring Boot API or React frontend; deploy those to ECS, App Runner, Elastic
  Beanstalk, or another approved runtime separately.
- Backend processed URLs remain presigned S3 URLs rather than CloudFront URLs.
- Authentication, authorization, tenant isolation, WAF, custom KMS keys, cross-region replication, and multi-account
  state backends are intentionally outside this learning implementation.
