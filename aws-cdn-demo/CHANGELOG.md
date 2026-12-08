# Changelog

## Local Floci CDN

- Added Nginx local CDN proxy on port `4567`.
- Registered images now return `http://localhost:4567/uploads/<key>` by default.
- CDN responses include cache headers and `X-CDN-Cache` status.

## CDN delivery

- Added CloudFront Origin Access Control Terraform infrastructure for private real-AWS S3 delivery.
- Backend now uses AWS default credentials in real-AWS mode and test credentials only for Floci.
- Image registration verifies that the uploaded S3 object exists before returning its CDN URL.

## Image delivery

- Added broken-image fallback messaging in the consumer gallery.
- Verified CDN URL GET/CORS and valid PNG delivery through Floci.

## Upload reliability

- Added `media-bucket` CORS rules for browser PUT uploads from the React app.
- Added phase-specific uploader error reporting for `Failed to fetch` diagnostics.

## Build tooling

- Migrated the backend from Maven to Gradle Groovy with the Spring Boot and dependency-management plugins.

## Unreleased

- Added Floci Docker Compose setup for S3 and `media-bucket` creation.
- Added Gradle Groovy-built Spring Boot presigned upload and in-memory image registration APIs.
- Consolidated uploader and consumer functionality into one React app with `/uploader` and `/consumer` routes.
- Added local CDN URL and real AWS/CloudFront OAC switching documentation.
