# Local Phase 1 Infrastructure

Terraform environment for the implemented Phase 2–4 application using Floci. It reuses the shared S3, DynamoDB, SQS,
IAM, and Lambda modules.

From `event-driven-document-processing/`:

```bash
make phase0-start
make phase3-build
make phase1-plan
make phase1-apply
terraform -chdir=infra/envs/local output
```

Defaults create `edp-local-ingest`, `edp-local-processed`, `edp-local-documents`, the processor Lambda, S3 notification,
and DLQ. The Lambda receives the internal `http://floci:4566` endpoint.

Run `make phase1-destroy` to remove resources. Bucket `force_destroy` is enabled only in this local environment.
`docker compose down -v` additionally deletes Floci's persisted emulator data.
