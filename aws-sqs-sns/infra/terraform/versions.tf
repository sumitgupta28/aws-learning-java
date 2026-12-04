terraform {
  required_version = ">= 1.6" # also works with OpenTofu >= 1.6

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }

  # Local state: this demo is usually applied against an in-memory Floci. After a Floci restart, delete
  # terraform.tfstate* and apply again. Use an S3 backend for a real AWS account.
}
