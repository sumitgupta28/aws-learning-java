output "cluster_name" {
  value = aws_eks_cluster.main.name
}

output "cluster_endpoint" {
  value = aws_eks_cluster.main.endpoint
}

output "deployer_role_arn" {
  value = aws_iam_role.deployer.arn
}

output "ecr_repository_urls" {
  value = { for name, repo in aws_ecr_repository.app : name => repo.repository_url }
}

# Registry host for docker login, e.g. 000000000000.dkr.ecr.us-east-1.localhost:4566
output "ecr_registry" {
  value = split("/", values(aws_ecr_repository.app)[0].repository_url)[0]
}
