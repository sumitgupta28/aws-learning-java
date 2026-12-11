# AWS CloudFront infrastructure

Terraform infrastructure for the [AWS CDN demo](../README.md). It provisions the real-AWS counterpart to the local Floci S3 and Nginx CDN path: private media storage with CloudFront delivery.

```mermaid
flowchart LR
    Viewer --> CF[CloudFront distribution]
    CF -->|OAC signed request| S3[(Private S3 bucket)]
    Backend[Demo backend] -->|returns CDN URL| Viewer
    Backend -->|presigned upload| S3
```

## Purpose and decision

The stack chooses S3 Origin Access Control (OAC) with a bucket policy restricted to this CloudFront distribution. This keeps S3 private while allowing CDN reads. Alternative: a public bucket or legacy Origin Access Identity would work functionally, but respectively expose the origin or use an older integration. Terraform is appropriate here because CloudFront, OAC, bucket policy, and outputs form one deployable unit; local Docker Compose remains responsible for the learning environment.

```bash
cd aws-cdn-demo/infra
terraform init
terraform apply -var='bucket_name=your-unique-media-bucket'
terraform output cloudfront_url
```

Configure the backend with the output URL:

```bash
AWS_S3_ENDPOINT= CDN_BASE_URL=https://<cloudfront-domain> ./gradlew bootRun
```

With `AWS_S3_ENDPOINT` empty, the backend uses the AWS default credential provider chain. See the [parent README](../README.md#switching-to-real-aws-s3-and-cloudfront) for application-side requirements and production credential guidance.
