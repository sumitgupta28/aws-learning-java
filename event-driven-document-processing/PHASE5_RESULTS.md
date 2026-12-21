# Phase 5 Results

Phase 5 implements reusable Terraform modules and validates both local Floci and real AWS environments. It adds AWS
production delivery and observability while preserving the Phase 2–4 application contracts.

## Implemented resources

- Private ingest and processed S3 buckets with public access blocked.
- Browser direct-upload CORS on the ingest bucket.
- PAY_PER_REQUEST DynamoDB documents table.
- SQS processor DLQ.
- Java 21 Lambda, least-privilege IAM role, S3 notification, retry configuration.
- CloudFront distribution with OAC and SigV4 signing.
- Processed-bucket policy scoped to the CloudFront service principal and distribution ARN.
- CloudWatch Lambda, duration, and DLQ alarms.
- CloudWatch dashboard for Lambda, DynamoDB, and SQS.
- Optional SNS email notification and Route 53/ACM custom domain.

## Verification

```bash
make infra-validate
```

Both `infra/envs/local` and `infra/envs/aws` initialize and report valid configurations with the AWS provider 5.100.

## Deployment commands

Local:

```bash
make phase0-start
make phase3-build
make phase1-apply
```

AWS:

```bash
cp infra/envs/aws/terraform.tfvars.example infra/envs/aws/terraform.tfvars
make phase5-plan
cd infra/envs/aws
terraform apply tfplan
```

See [DEPLOYMENT_AWS.md](./DEPLOYMENT_AWS.md) for verification and teardown.
