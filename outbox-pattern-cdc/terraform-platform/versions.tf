terraform {
  required_version = ">= 1.10" # S3 backend native locking (use_lockfile)
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }

  # Remote state in Floci S3. Bucket, endpoint and credentials come from
  # ../backend-config/<env>.s3.tfbackend (terraform init -backend-config=...).
  backend "s3" {
    key = "outbox-cdc/platform.tfstate"
  }
}
