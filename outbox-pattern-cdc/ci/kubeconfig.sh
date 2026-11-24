#!/usr/bin/env bash
# Writes a kubeconfig for the Floci EKS cluster, authenticating as the deployer role.
# Must run on the floci-net Docker network (Jenkins, or a container started by port-forward.sh).
#   KUBECONFIG=... ./kubeconfig.sh <cluster-name> <deployer-role-arn>
set -euo pipefail
CLUSTER="$1"
ROLE_ARN="$2"

aws eks update-kubeconfig --name "$CLUSTER" --role-arn "$ROLE_ARN" --alias "$CLUSTER" >/dev/null
# Floci's k3s API certificate has SANs for "kubernetes"/"localhost" but not the container hostname used in
# network mode, so verify the certificate against the "kubernetes" name (CA verification stays on).
kubectl config set-cluster "$(kubectl config view -o jsonpath="{.contexts[?(@.name=='$CLUSTER')].context.cluster}")" \
  --tls-server-name=kubernetes >/dev/null
kubectl config use-context "$CLUSTER" >/dev/null
echo "kubeconfig ready for cluster $CLUSTER (role $ROLE_ARN)"
