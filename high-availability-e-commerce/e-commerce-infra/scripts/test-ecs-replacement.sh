#!/usr/bin/env bash
set -euo pipefail

export AWS_ACCESS_KEY_ID="${AWS_ACCESS_KEY_ID:-test}"
export AWS_SECRET_ACCESS_KEY="${AWS_SECRET_ACCESS_KEY:-test}"
export AWS_DEFAULT_REGION="${AWS_DEFAULT_REGION:-us-east-1}"

endpoint="${FLOCI_ENDPOINT:-http://localhost:4566}"
cluster="${ECS_CLUSTER:-hae-cluster}"
service="${ECS_SERVICE:-hae-order-service}"

original_task=$(aws --endpoint-url "$endpoint" ecs list-tasks \
    --cluster "$cluster" \
    --service-name "$service" \
    --desired-status RUNNING \
    --query 'taskArns[0]' \
    --output text)

[[ "$original_task" != "None" ]]
echo "Stopping ECS task ${original_task##*/}..."
aws --endpoint-url "$endpoint" ecs stop-task \
    --cluster "$cluster" \
    --task "$original_task" \
    --reason "Local service replacement verification" >/dev/null

echo "Waiting for ECS service replacement..."
for _ in $(seq 1 60); do
    replacement_task=$(aws --endpoint-url "$endpoint" ecs list-tasks \
        --cluster "$cluster" \
        --service-name "$service" \
        --desired-status RUNNING \
        --query 'taskArns[0]' \
        --output text)
    running=$(aws --endpoint-url "$endpoint" ecs describe-services \
        --cluster "$cluster" \
        --services "$service" \
        --query 'services[0].runningCount' \
        --output text)

    if [[ "$replacement_task" != "None" && "$replacement_task" != "$original_task" && "$running" -eq 1 ]]; then
        echo "Replacement task ${replacement_task##*/} is running."
        exit 0
    fi
    sleep 2
done

echo "ECS service did not replace the stopped task in time." >&2
exit 1

