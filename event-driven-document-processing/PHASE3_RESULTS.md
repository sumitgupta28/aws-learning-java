# Phase 3 Results

The Java 21 document processor Lambda implements event-driven image and PDF processing for the Phase 2 document
schema. The focused processor tests pass without external AWS resources, and the Gradle Shadow build produces a
deployable fat JAR.

## Implemented flow

1. Parse `uploads/<documentId>/<file>` from the S3 event.
2. Read the current document state and ignore duplicate `COMPLETED` events.
3. Atomically claim only a `PENDING` document as `PROCESSING`.
4. Copy/thumbnail images with Java ImageIO or extract PDF metadata/summary with PDFBox.
5. Write the processed S3 keys and metadata to DynamoDB with status `COMPLETED`.
6. On failure, persist `FAILED` and rethrow for Lambda retry and DLQ delivery.

## Artifacts

```text
processor-lambda/build/libs/document-processor.jar
handler: com.example.document.processor.DocumentLambdaHandler::handleRequest
```

## Verification

```bash
make phase3-test
make phase3-build
```

## Deployment prerequisite

Phase 1 reusable infrastructure is not present in this repository yet, so this phase builds and unit-tests the Lambda
but does not claim end-to-end Floci deployment. Phase 1 must create the two buckets, documents table, SQS DLQ, Lambda
execution role, function, and S3 notification. Use `http://floci:4566` as `AWS_ENDPOINT_URL` inside local Lambda
containers; host-side tools continue using `http://localhost:4566`.
