#!/usr/bin/env bash
# Manually create the demo bucket + CORS rule in Floci.
# Not needed normally: the backend does this on startup (app.s3.init-bucket=true).
set -euo pipefail

ENDPOINT="${ENDPOINT:-http://localhost:4566}"
BUCKET="${BUCKET:-file-upload-demo}"
ORIGIN="${ORIGIN:-http://localhost:5173}"

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1
unset AWS_PROFILE

aws --endpoint-url "$ENDPOINT" s3api create-bucket --bucket "$BUCKET" >/dev/null 2>&1 || true
aws --endpoint-url "$ENDPOINT" s3api put-bucket-cors --bucket "$BUCKET" --cors-configuration "{
  \"CORSRules\": [{
    \"AllowedOrigins\": [\"$ORIGIN\"],
    \"AllowedMethods\": [\"PUT\", \"GET\", \"HEAD\"],
    \"AllowedHeaders\": [\"*\"],
    \"ExposeHeaders\": [\"ETag\"],
    \"MaxAgeSeconds\": 3000
  }]
}"
echo "Bucket '$BUCKET' ready at $ENDPOINT with CORS for $ORIGIN"
