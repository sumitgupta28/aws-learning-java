#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
MODULE_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
TERRAFORM_DIR="${SCRIPT_DIR}/terraform"
ENDPOINT="${AWS_ENDPOINT_URL:-http://localhost:4566}"
SUCCESS_FILE="$(mktemp "${TMPDIR:-/tmp}/edp-phase0-success.XXXXXX")"
FAILURE_FILE="$(mktemp "${TMPDIR:-/tmp}/edp-phase0-failure.XXXXXX")"

export AWS_ACCESS_KEY_ID="${AWS_ACCESS_KEY_ID:-test}"
export AWS_SECRET_ACCESS_KEY="${AWS_SECRET_ACCESS_KEY:-test}"
export AWS_DEFAULT_REGION="${AWS_REGION:-us-east-1}"
export AWS_PAGER=""

cleanup() {
  rm -f "${SUCCESS_FILE}" "${FAILURE_FILE}"
}
trap cleanup EXIT

aws_local() {
  aws --endpoint-url "${ENDPOINT}" "$@"
}

wait_for_marker() {
  local key="$1"
  local expected_status="$2"
  local attempts=40

  for ((attempt = 1; attempt <= attempts; attempt++)); do
    marker="$(
      aws_local dynamodb get-item \
        --table-name edp-phase0-probe-table \
        --key "{\"bucketAndKey\":{\"S\":\"edp-phase0-ingest#${key}\"}}" \
        --query 'Item.status.S' \
        --output text 2>/dev/null || true
    )"
    if [[ "${marker}" == "${expected_status}" ]]; then
      printf 'DynamoDB marker %s=%s\n' "${key}" "${marker}"
      return 0
    fi
    sleep 2
  done

  printf 'Timed out waiting for DynamoDB marker %s=%s\n' "${key}" "${expected_status}" >&2
  return 1
}

cd "${TERRAFORM_DIR}"
terraform init -upgrade -input=false
terraform validate
terraform apply -auto-approve -input=false
DLQ_URL="$(terraform output -raw lambda_dlq_url)"
aws_local sqs purge-queue --queue-url "${DLQ_URL}"

SUCCESS_KEY="probe/phase0-$(date +%s).txt"
printf 'phase0-success\n' > "${SUCCESS_FILE}"
aws_local s3api put-object \
  --bucket edp-phase0-ingest \
  --key "${SUCCESS_KEY}" \
  --body "${SUCCESS_FILE}"
wait_for_marker "${SUCCESS_KEY}" COMPLETED

FAILURE_KEY="fail/phase0-$(date +%s).txt"
printf 'phase0-failure\n' > "${FAILURE_FILE}"
aws_local s3api put-object \
  --bucket edp-phase0-ingest \
  --key "${FAILURE_KEY}" \
  --body "${FAILURE_FILE}"
wait_for_marker "${FAILURE_KEY}" FAILED

printf 'Waiting for asynchronous failure to reach DLQ...\n'
for ((attempt = 1; attempt <= 60; attempt++)); do
  message_count="$(
    aws_local sqs get-queue-attributes \
      --queue-url "${DLQ_URL}" \
      --attribute-names ApproximateNumberOfMessages \
      --query 'Attributes.ApproximateNumberOfMessages' \
      --output text
  )"
  if (( message_count > 0 )); then
    printf 'DLQ message count=%s\n' "${message_count}"
    dlq_body="$(
      aws_local sqs receive-message \
        --queue-url "${DLQ_URL}" \
        --visibility-timeout 0 \
        --max-number-of-messages 1 \
        --query 'Messages[0].Body' \
        --output text
    )"
    if [[ "${dlq_body}" != *"${FAILURE_KEY}"* ]]; then
      printf 'DLQ message does not contain failed key %s\n%s\n' "${FAILURE_KEY}" "${dlq_body}" >&2
      exit 1
    fi
    printf 'DLQ message contains failed key %s\n' "${FAILURE_KEY}"
    exit 0
  fi
  sleep 2
done

printf 'Timed out waiting for the Lambda DLQ\n' >&2
exit 1
