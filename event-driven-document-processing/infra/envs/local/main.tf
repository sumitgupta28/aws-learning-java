provider "aws" {
  region                      = var.aws_region
  access_key                  = "test"
  secret_key                  = "test"
  skip_credentials_validation = true
  skip_requesting_account_id  = true
  skip_metadata_api_check     = true
  s3_use_path_style           = true

  endpoints {
    dynamodb = var.endpoint_url
    iam      = var.endpoint_url
    lambda   = var.endpoint_url
    s3       = var.endpoint_url
    sqs      = var.endpoint_url
    sts      = var.endpoint_url
  }
}

module "storage" {
  source = "../../modules/storage"

  name_prefix                    = var.name_prefix
  frontend_origin                = var.frontend_origin
  force_destroy                  = true
  point_in_time_recovery_enabled = false
}

module "messaging" {
  source = "../../modules/messaging"

  name_prefix = var.name_prefix
}

module "compute" {
  source = "../../modules/compute"

  name_prefix           = var.name_prefix
  ingest_bucket_name    = module.storage.ingest_bucket_name
  ingest_bucket_arn     = module.storage.ingest_bucket_arn
  processed_bucket_name = module.storage.processed_bucket_name
  processed_bucket_arn  = module.storage.processed_bucket_arn
  documents_table_name  = module.storage.documents_table_name
  documents_table_arn   = module.storage.documents_table_arn
  dlq_arn               = module.messaging.dlq_arn
  lambda_jar_path       = var.lambda_jar_path
  aws_region            = var.aws_region
  lambda_endpoint_url   = var.lambda_endpoint_url
}
