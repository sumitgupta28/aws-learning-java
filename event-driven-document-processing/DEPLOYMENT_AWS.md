Here is the complete content for `infra/envs/aws/DEPLOYMENT_AWS.md` ready to copy and save into your repository:

```markdown
# AWS Production Deployment & Validation Checklist

This runbook covers deploying and validating **Phase 5: AWS Production Parity** (`infra/envs/aws/`) for the **Event-Driven Media & Document Processing Platform**. It reuses the shared Terraform modules from `infra/modules/` and layers on AWS-only production resources: **CloudFront with Origin Access Control (OAC)**, **CloudWatch dashboard and alarms**, and **optional Route 53 + ACM custom domain wiring**.

---

## 0. Production File Layout (`infra/envs/aws/`)

```text
infra/envs/aws/
├── versions.tf              # Terraform & AWS provider constraints (standard AWS auth, no endpoint overrides)
├── variables.tf             # Environment, region, domain/Route 53 toggle, alarm thresholds
├── main.tf                  # Reuses infra/modules/* + adds CloudFront OAC, CloudWatch, optional Route 53
├── outputs.tf               # CloudFront domain, bucket names, table name, DLQ URL, dashboard URL
├── terraform.tfvars.example # Template for required production variables
└── DEPLOYMENT_AWS.md        # This runbook

```

### Key Terraform Variables & Outputs

* **Variables (`variables.tf`):**
* `aws_region` (e.g., `us-east-1`)
* `environment` (e.g., `prod` or `staging`)
* `frontend_origin` (exact CORS origin for direct browser S3 `PUT` uploads)
* `lambda_jar_path` (path to the built `shadowJar` artifact)
* `domain_name` (default `""` — keeps Route 53 optional)
* `hosted_zone_name` (default `""`)
* `acm_certificate_arn` (default `""` — must be in `us-east-1` for CloudFront)
* `alert_email` (default `""` — optional SNS alarm subscription)


* **Outputs (`outputs.tf`):**
* `ingest_bucket_name`, `processed_bucket_name`
* `dynamodb_table_name`, `sqs_dlq_url`
* `lambda_function_name`, `lambda_execution_role_arn`
* `cloudfront_domain_name`, `cloudfront_distribution_id`
* `cloudwatch_dashboard_url`
* `custom_domain_url` (when Route 53 is enabled)



---

## 1. Pre-Flight

* [ ] AWS CLI configured (`aws sts get-caller-identity` returns the target account).
* [ ] Processor Lambda fat JAR built: `./gradlew :processor-lambda:shadowJar`.
* [ ] `infra/envs/aws/terraform.tfvars` populated from `terraform.tfvars.example` (no secrets committed).
* [ ] Confirm no `endpoint_url` override is set and `force_path_style = false` for AWS virtual-hosted S3 URLs.
* [ ] If enabling Route 53 custom domain: ACM certificate exists in `us-east-1` and status is `ISSUED`.

---

## 2. Deploy Infrastructure

* [ ] Navigate to the AWS environment directory and initialize:
```bash
cd infra/envs/aws
terraform init

```


* [ ] Generate and review the execution plan:
```bash
terraform plan -out=tfplan

```


* [ ] Verify no accidental destroys.
* [ ] Confirm **CloudFront OAC** (`signing_behavior = "always"`, `signing_protocol = "sigv4"`) and `s3_processed_bucket` policy scoped to `cloudfront.amazonaws.com` with `AWS:SourceArn`.
* [ ] Confirm **CloudWatch Dashboard** and **Alarms** (Lambda Errors, Lambda p95 Duration, SQS DLQ Visible Messages) are included.
* [ ] Confirm Route 53 `A` Alias record is only planned if `var.domain_name != ""`.


* [ ] Apply the plan:
```bash
terraform apply tfplan

```


* [ ] Record all Terraform outputs: `cloudfront_domain_name`, `ingest_bucket_name`, `processed_bucket_name`, `dynamodb_table_name`, `sqs_dlq_url`, and `cloudwatch_dashboard_url`.

---

## 3. Application Configuration

* [ ] **Backend (`backend/`):** Configure environment variables with **no** `AWS_ENDPOINT_URL` set (uses real AWS virtual-hosted S3 URLs).
* [ ] Set `S3_INGEST_BUCKET`, `S3_PROCESSED_BUCKET`, `DYNAMODB_TABLE`, `AWS_REGION`, and `CLOUDFRONT_DOMAIN` to match Terraform outputs.
* [ ] **Frontend (`frontend/`):** Build with the production `VITE_API_BASE_URL` pointing to your deployed Spring Boot API.

---

## 4. Security Verification

* [ ] Direct public access to `s3_processed_bucket` returns `403 Forbidden`.
* [ ] Direct public access to `s3_ingest_bucket` returns `403 Forbidden`.
* [ ] S3 CORS on `s3_ingest_bucket` allows `PUT` **only** from `var.frontend_origin`.
* [ ] Lambda IAM execution role enforces least privilege (no `*` actions/resources; scoped to ingest `s3:GetObject`, processed `s3:PutObject`, DynamoDB `GetItem`/`UpdateItem`, DLQ `sqs:SendMessage`, and CloudWatch Logs).

---

## 5. End-to-End Smoke Tests

* [ ] `GET /actuator/health` returns `UP`.
* [ ] Request a presigned URL via `POST /api/v1/documents/upload-url` → verify DynamoDB record is created with `status = PENDING`.
* [ ] Upload a `.png`/`.jpg` directly to the presigned `PUT` URL → returns `200 OK`.
* [ ] Verify Lambda is triggered via `S3:ObjectCreated` and CloudWatch Logs contain structured JSON (`documentId`, `bucket`, `key`, `processingTimeMs`, `status`).
* [ ] Verify DynamoDB record transitions to `COMPLETED` with `thumbnailKey` and `metadata`.
* [ ] Verify processed asset loads over HTTPS via `https://<cloudfront_domain_name>/<thumbnailKey>` (or custom Route 53 domain).
* [ ] Repeat the smoke test with a `.pdf` file and verify page count and metadata extraction.

---

## 6. Failure & Observability Check

* [ ] Upload a corrupt/unsupported file (or simulate a failure) → verify message lands in SQS DLQ and DynamoDB updates to `FAILED` with `errorMessage`.
* [ ] Confirm CloudWatch Alarms (`Lambda Errors`, `Lambda Duration p95`, `DLQ Visible Messages`) exist and transition out of `INSUFFICIENT_DATA`.
* [ ] Open `cloudwatch_dashboard_url` and confirm Lambda, DynamoDB, and SQS DLQ metrics populate.

---

## 7. Teardown (When Finished Testing)

* [ ] Empty both S3 buckets (`ingest` and `processed`) so Terraform can delete them cleanly.
* [ ] Run:
```bash
cd infra/envs/aws
terraform destroy

```



```

```