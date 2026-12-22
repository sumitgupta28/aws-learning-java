#!/usr/bin/env bash
set -euo pipefail

export AWS_ACCESS_KEY_ID="${AWS_ACCESS_KEY_ID:-test}"
export AWS_SECRET_ACCESS_KEY="${AWS_SECRET_ACCESS_KEY:-test}"
export AWS_DEFAULT_REGION="${AWS_DEFAULT_REGION:-us-east-1}"

endpoint="${FLOCI_ENDPOINT:-http://localhost:4566}"
cluster="${ECS_CLUSTER:-hae-cluster}"
service="${ECS_SERVICE:-hae-order-service}"
log_group="${ECS_LOG_GROUP:-/ecs/hae/order-service}"
task_role_arn="arn:aws:iam::000000000000:role/hae-order-task"
cart_table_arn="arn:aws:dynamodb:us-east-1:000000000000:table/hae-carts"
tooling_instance_id=$(terraform -chdir="$(dirname "$0")/../terraform/local" output -raw tooling_instance_id)
private_zone_id=$(terraform -chdir="$(dirname "$0")/../terraform/local" output -raw private_zone_id)

echo "Checking ECS service..."
service_json=$(aws --endpoint-url "$endpoint" ecs describe-services \
    --cluster "$cluster" \
    --services "$service")

desired=$(jq -r '.services[0].desiredCount' <<<"$service_json")
running=$(jq -r '.services[0].runningCount' <<<"$service_json")

[[ "$desired" -ge 1 ]]
[[ "$running" -eq "$desired" ]]

task_arn=$(aws --endpoint-url "$endpoint" ecs list-tasks \
    --cluster "$cluster" \
    --service-name "$service" \
    --desired-status RUNNING \
    --query 'taskArns[0]' \
    --output text)
task_id="${task_arn##*/}"
task_container=$(docker ps --filter "name=$task_id" --format '{{.Names}}' | head -1)

[[ -n "$task_container" ]]

curl_task() {
    docker run --rm --network hae-net curlimages/curl:8.17.0 \
        --fail --silent --show-error "$@"
}

base_url="http://$task_container:8099"

echo "Checking ECS task health..."
health=""
for _ in $(seq 1 60); do
    health=$(curl_task "$base_url/actuator/health" 2>/dev/null || true)
    if [[ "$(jq -r '.status // empty' <<<"$health" 2>/dev/null || true)" == "UP" ]]; then
        break
    fi
    sleep 2
done
[[ "$(jq -r '.status' <<<"$health")" == "UP" ]]

echo "Checking Floci RDS-backed products..."
products=$(curl_task "$base_url/api/v1/products")
[[ "$(jq 'length' <<<"$products")" -ge 1 ]]

echo "Checking Floci DynamoDB cart and order flow..."
cart=$(curl_task -X POST "$base_url/api/v1/carts")
cart_id=$(jq -r '.cartId' <<<"$cart")
curl_task -X PUT "$base_url/api/v1/carts/$cart_id/items" \
    -H 'Content-Type: application/json' \
    -d '{"productId":"11111111-1111-1111-1111-111111111111","quantity":1}' >/dev/null

idempotency_key="smoke-$(date +%s)"
first=$(curl_task -X POST "$base_url/api/v1/orders" \
    -H 'Content-Type: application/json' \
    -H "Idempotency-Key: $idempotency_key" \
    -d "{\"cartId\":\"$cart_id\"}")
second=$(curl_task -X POST "$base_url/api/v1/orders" \
    -H 'Content-Type: application/json' \
    -H "Idempotency-Key: $idempotency_key" \
    -d "{\"cartId\":\"$cart_id\"}")

[[ "$(jq -r '.id' <<<"$first")" == "$(jq -r '.id' <<<"$second")" ]]

echo "Checking CloudWatch log delivery..."
log_streams=$(aws --endpoint-url "$endpoint" logs describe-log-streams \
    --log-group-name "$log_group" \
    --order-by LogStreamName \
    --descending \
    --limit 5)
[[ "$(jq '.logStreams | length' <<<"$log_streams")" -ge 1 ]]

echo "Checking IAM allow and deny paths..."
simulations=$(aws --endpoint-url "$endpoint" iam simulate-principal-policy \
    --policy-source-arn "$task_role_arn" \
    --action-names dynamodb:GetItem dynamodb:CreateTable \
    --resource-arns "$cart_table_arn")
[[ "$(jq -r '.EvaluationResults[] | select(.EvalActionName == "dynamodb:GetItem") | .EvalDecision' \
    <<<"$simulations")" == "allowed" ]]
[[ "$(jq -r '.EvaluationResults[] | select(.EvalActionName == "dynamodb:CreateTable") | .EvalDecision' \
    <<<"$simulations")" == "implicitDeny" ]]

echo "Checking zero-ingress tooling and SSM command execution..."
tooling_group=$(aws --endpoint-url "$endpoint" ec2 describe-security-groups \
    --filters "Name=group-name,Values=hae-tooling" \
    --query 'SecurityGroups[0].GroupId' \
    --output text)
ingress_count=$(aws --endpoint-url "$endpoint" ec2 describe-security-groups \
    --group-ids "$tooling_group" \
    --query 'length(SecurityGroups[0].IpPermissions)' \
    --output text)
[[ "$ingress_count" -eq 0 ]]

command_id=$(aws --endpoint-url "$endpoint" ssm send-command \
    --instance-ids "$tooling_instance_id" \
    --document-name AWS-RunShellScript \
    --parameters 'commands=echo ssm-ok' \
    --query 'Command.CommandId' \
    --output text)
for _ in $(seq 1 30); do
    command_status=$(aws --endpoint-url "$endpoint" ssm get-command-invocation \
        --command-id "$command_id" \
        --instance-id "$tooling_instance_id" \
        --query 'Status' \
        --output text 2>/dev/null || true)
    [[ "$command_status" != "Success" ]] || break
    sleep 2
done
[[ "$command_status" == "Success" ]]

echo "Checking private Route 53 records..."
records=$(aws --endpoint-url "$endpoint" route53 list-resource-record-sets \
    --hosted-zone-id "$private_zone_id")
[[ "$(jq '[.ResourceRecordSets[] | select(.Name == "orders.hae.internal.")] | length' \
    <<<"$records")" -eq 1 ]]
[[ "$(jq '[.ResourceRecordSets[] | select(.Name == "tooling.hae.internal.")] | length' \
    <<<"$records")" -eq 1 ]]

echo "Smoke test passed for task $task_id."

