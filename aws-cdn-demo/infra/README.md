# AWS CloudFront Infrastructure

Creates a private S3 bucket with CloudFront Origin Access Control (OAC).

```bash
cd aws-cdn-demo/infra
terraform init
terraform apply -var='bucket_name=your-unique-media-bucket'
terraform output cloudfront_url
```

Set the output URL in the backend:

```bash
AWS_S3_ENDPOINT= CDN_BASE_URL=https://<cloudfront-domain> ./gradlew bootRun
```

The backend automatically uses the AWS default credential provider chain when `AWS_S3_ENDPOINT` is empty.
