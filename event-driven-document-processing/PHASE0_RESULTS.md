# Phase 0 Results

The Phase 0 Floci probe proves that the planned event-driven architecture can
run locally without a processor-specific relay. A browser-compatible S3 upload
event can invoke a Java 21 Lambda, and that Lambda can update DynamoDB and route
an asynchronous failure to SQS.

## Decision: problem / alternatives / chosen approach

- **Problem:** The platform depends on local `S3:ObjectCreated -> Lambda` delivery
  and AWS service access from the Lambda container.
- **Alternatives:** Use a local-only polling relay, run the processor directly
  from the backend, or require real AWS for processing.
- **Chosen approach:** Keep the normal S3 notification and Lambda architecture
  for both Floci and AWS. Phase 1 can proceed without a separate local processor
  branch.

```mermaid
flowchart LR
    CLI[AWS CLI or browser] -->|PUT object| S3[(Floci S3 ingest)]
    S3 -->|ObjectCreated event| Lambda[Java 21 Lambda]
    Lambda -->|PutItem| DDB[(DynamoDB)]
    Lambda -->|async failure| DLQ[SQS DLQ]
```

## Measured environment

| Component | Result |
|---|---|
| Floci | 2.5.0 |
| Terraform | 1.15.5 |
| AWS provider | 5.100.0 |
| Gradle | 9.1.0 |
| Java | 21 toolchain |
| Lambda runtime | Java 21 |
| Local endpoint | `http://localhost:4566` |
| Lambda endpoint | `http://floci:4566` |
| Lambda image | `public.ecr.aws/lambda/java:21` |

## Verification results

All Phase 0 gates passed:

| Gate | Result |
|---|---|
| Floci starts healthy with Lambda Docker support | Pass |
| Terraform provisions S3, DynamoDB, IAM, Lambda, SQS, permission, and S3 notification | Pass |
| Java 21 fat JAR deploys to Floci | Pass |
| S3 object creation invokes Lambda | Pass |
| Lambda writes a `COMPLETED` DynamoDB marker | Pass |
| Forced exception writes `FAILED` and invokes asynchronous retries | Pass |
| Failed event reaches the configured SQS DLQ after one retry | Pass |
| DLQ payload contains the failed S3 key | Pass |
| Terraform destroy succeeds with uploaded objects present | Pass |
| Floci volume reset followed by clean apply and verification succeeds | Pass |

## Architecture findings

1. Floci must receive `/var/run/docker.sock` so it can launch Lambda runtime
   containers.
2. `FLOCI_SERVICES_LAMBDA_DOCKER_NETWORK` must name the shared Docker network.
3. Lambda containers reach Floci at `http://floci:4566`; the host and browser use
   `http://localhost:4566`.
4. Floci returns SQS queue URLs with the internal `floci` hostname. AWS CLI uses
   the explicit `--endpoint-url http://localhost:4566`, which remains required
   for host-side verification.
5. With a cold runtime image cache, the first invocation pulls the AWS Lambda
   Java 21 image and may take roughly 30 seconds.
6. `FLOCI_SERVICES_LAMBDA_EPHEMERAL=false` keeps the warm Lambda runtime visible
   for this probe. Phase 3 should reconsider the setting for parity and reset
   speed.
7. The event-invoke configuration limits asynchronous failures to one retry.
   Floci retries the event and then delivers the failure record to the configured
   DLQ.
8. IAM enforcement is not enabled in Floci. Terraform still defines scoped
   policies so the same policy design can be reviewed before AWS deployment.

## Commands

Run all commands from `event-driven-document-processing/`.

Build and test the probe:

```bash
make phase0-build
```

Start Floci and run the complete infrastructure/event verification:

```bash
make phase0-verify
```

Expected outcomes include:

```text
DynamoDB marker probe/...=COMPLETED
DynamoDB marker fail/...=FAILED
DLQ message count=1
DLQ message contains failed key fail/...
```

Destroy only the Terraform resources:

```bash
make phase0-destroy
```

Destroy resources and remove the Floci volume:

```bash
make phase0-reset
```

`phase0-reset` deletes only this module's isolated emulator state. It is not
safe to run a second Floci emulator on port `4566` while the probe is active.

## Phase 1 implications

- Reuse the proven S3 notification and Lambda event contract.
- Refactor probe infrastructure into reusable `infra/modules/`; do not preserve
  duplicate Phase 0 resource definitions indefinitely.
- Replace the probe's DynamoDB write with conditional document-state transitions.
- Preserve separate host and container endpoint properties.
- Keep conditional path-style S3 access and Java Lambda packaging for Floci/AWS
  parity.
- Add object-level idempotency before processing, because Floci demonstrably
  retries failed asynchronous events.
