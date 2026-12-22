provider "aws" {
  region                      = var.aws_region
  access_key                  = "test"
  secret_key                  = "test"
  skip_credentials_validation = true
  skip_metadata_api_check     = true
  skip_requesting_account_id  = true
  skip_region_validation      = true

  endpoints {
    acm            = var.floci_endpoint
    cloudwatchlogs = var.floci_endpoint
    dynamodb       = var.floci_endpoint
    ec2            = var.floci_endpoint
    ecr            = var.floci_endpoint
    ecs            = var.floci_endpoint
    elbv2          = var.floci_endpoint
    iam            = var.floci_endpoint
    rds            = var.floci_endpoint
    route53        = var.floci_endpoint
    sns            = var.floci_endpoint
    ssm            = var.floci_endpoint
    sts            = var.floci_endpoint
  }
}

