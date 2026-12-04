locals {
  is_local = var.use_local_endpoint
}

provider "aws" {
  region = var.aws_region

  # Floci accepts any credentials; real AWS uses the normal credential chain (profile, SSO, env, ...).
  access_key = local.is_local ? "test" : null
  secret_key = local.is_local ? "test" : null

  skip_credentials_validation = local.is_local
  skip_metadata_api_check     = local.is_local
  skip_requesting_account_id  = local.is_local

  dynamic "endpoints" {
    for_each = local.is_local ? [1] : []
    content {
      ec2            = var.local_endpoint
      ecr            = var.local_endpoint
      ecs            = var.local_endpoint
      elbv2          = var.local_endpoint
      iam            = var.local_endpoint
      cloudwatchlogs = var.local_endpoint
      rds            = var.local_endpoint
      secretsmanager = var.local_endpoint
      sns            = var.local_endpoint
      sqs            = var.local_endpoint
      sts            = var.local_endpoint
    }
  }

  default_tags {
    tags = {
      Project   = var.project_name
      ManagedBy = "terraform"
    }
  }
}

data "aws_caller_identity" "current" {}
