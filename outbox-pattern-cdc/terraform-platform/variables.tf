variable "endpoint" {
  description = "AWS endpoint override. Floci on localhost:4566 from the host, http://floci:4566 from the floci-net network."
  type        = string
  default     = "http://localhost:4566"
}

variable "region" {
  type    = string
  default = "us-east-1"
}

variable "cluster_name" {
  type    = string
  default = "outbox-cdc"
}

variable "kubernetes_version" {
  type    = string
  default = "1.29"
}

variable "ecr_repositories" {
  description = "One ECR repository per deployable image."
  type        = list(string)
  default     = ["outbox-cdc/order-service", "outbox-cdc/frontend"]
}

variable "deployer_role_name" {
  description = "IAM role the CI pipeline assumes to deploy into the cluster (EKS access entry with cluster-admin)."
  type        = string
  default     = "outbox-cdc-deployer"
}
