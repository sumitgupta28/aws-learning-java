#!/usr/bin/env bash
# Full reset of the local Floci platform: removes Floci and the containers, volume and networks it created
# (EKS k3s clusters, ECR registry + its image data, VPC networks), then starts Floci again from docker-compose.yml.
# Use after a Floci restart or when state is inconsistent. Terraform state lives in Floci S3, so it is reset too.
# Jenkins (and its jenkins_home volume) is left alone. All pushed images are deleted.
set -euo pipefail
cd "$(dirname "$0")"

echo "Removing Floci and its sibling containers..."
docker rm -f floci $(docker ps -aq --filter name=floci-aws-) >/dev/null 2>&1 || true
# The ECR registry keeps images in a named volume. A fresh (in-memory) Floci re-adopts repositories it finds
# there, which then conflict with Terraform ("RepositoryAlreadyExistsException").
docker volume rm floci-aws-ecr-registry-data >/dev/null 2>&1 || true
# k3s cluster data volumes (one per EKS cluster).
for vol in $(docker volume ls -q | grep '^floci-aws-eks-' || true); do
  docker volume rm "$vol" >/dev/null
done
for net in $(docker network ls --format '{{.Name}}' | grep '^floci-aws-vpc-' || true); do
  docker network rm "$net" >/dev/null
done

echo "Starting Floci..."
docker compose up -d --wait floci
echo "Floci is up on http://localhost:4566 (network floci-net)."
