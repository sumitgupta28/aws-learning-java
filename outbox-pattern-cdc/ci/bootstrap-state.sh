#!/usr/bin/env bash
# Creates the Terraform state bucket in Floci if it does not exist yet (idempotent).
# Uses AWS_ENDPOINT_URL (default http://localhost:4566) and the usual AWS_* credentials.
set -euo pipefail

BUCKET="${TF_STATE_BUCKET:-tfstate-outbox-cdc}"
export AWS_ENDPOINT_URL="${AWS_ENDPOINT_URL:-http://localhost:4566}"
export AWS_REGION="${AWS_REGION:-us-east-1}" AWS_DEFAULT_REGION="${AWS_REGION:-us-east-1}"
export AWS_ACCESS_KEY_ID="${AWS_ACCESS_KEY_ID:-test}" AWS_SECRET_ACCESS_KEY="${AWS_SECRET_ACCESS_KEY:-test}"

if aws s3api head-bucket --bucket "$BUCKET" 2>/dev/null; then
  echo "State bucket $BUCKET already exists"
else
  aws s3api create-bucket --bucket "$BUCKET" >/dev/null
  aws s3api put-bucket-versioning --bucket "$BUCKET" --versioning-configuration Status=Enabled
  echo "Created state bucket $BUCKET (versioned)"
fi
