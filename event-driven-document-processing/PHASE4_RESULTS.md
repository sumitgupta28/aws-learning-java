# Phase 4 Results

The Phase 4 React frontend provides direct-to-S3 upload and a polling document-processing dashboard on port `5179`.

## Implemented flow

1. Validate PNG/JPEG/PDF size and type in the browser.
2. Request a presigned upload URL and pending record from the Phase 2 API.
3. Upload directly to S3 with live progress.
4. Poll document state while any item is `PENDING` or `PROCESSING`.
5. Display processing metadata, image thumbnails, processed/original download URLs, and errors.
6. Delete document records and associated S3 objects through the API.

## Verification

```bash
make phase4-test
make phase4-build
```

## Run

```bash
make phase4-install
make phase4-run
```

The Vite development proxy targets the Phase 2 backend at `http://localhost:8099`.

## End-to-end dependency

Phase 4 unit tests mock the API and upload transport. Complete Floci verification still depends on the missing Phase 1
resources and deployment of the Phase 3 processor.
