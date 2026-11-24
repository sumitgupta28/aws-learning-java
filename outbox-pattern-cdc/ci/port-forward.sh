#!/usr/bin/env bash
# Opens the deployed UI at http://localhost:5175. The cluster API is only reachable on the floci-net network,
# so kubectl runs in a throwaway container there and publishes the forwarded port to the host.
set -euo pipefail
NAMESPACE="${NAMESPACE:-outbox-cdc}"
LOCAL_PORT="${LOCAL_PORT:-5175}"
HERE="$(cd "$(dirname "$0")" && pwd)"

docker run --rm -it --name outbox-cdc-port-forward --network floci-net -p "${LOCAL_PORT}:${LOCAL_PORT}" \
  -e AWS_ACCESS_KEY_ID=test -e AWS_SECRET_ACCESS_KEY=test -e AWS_DEFAULT_REGION=us-east-1 \
  -e AWS_ENDPOINT_URL=http://floci:4566 \
  -v "$HERE/kubeconfig.sh:/kubeconfig.sh:ro" \
  --entrypoint sh alpine/k8s:1.31.4 -c "
    /kubeconfig.sh outbox-cdc arn:aws:iam::000000000000:role/outbox-cdc-deployer &&
    echo 'UI: http://localhost:${LOCAL_PORT}  (Ctrl+C to stop)' &&
    kubectl -n ${NAMESPACE} port-forward --address 0.0.0.0 svc/frontend ${LOCAL_PORT}:80"
