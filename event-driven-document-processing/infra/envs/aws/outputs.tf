output "ingest_bucket_name" {
  value = module.storage.ingest_bucket_name
}

output "processed_bucket_name" {
  value = module.storage.processed_bucket_name
}

output "dynamodb_table_name" {
  value = module.storage.documents_table_name
}

output "sqs_dlq_url" {
  value = module.messaging.dlq_url
}

output "lambda_function_name" {
  value = module.compute.lambda_function_name
}

output "lambda_execution_role_arn" {
  value = module.compute.lambda_execution_role_arn
}

output "cloudfront_distribution_id" {
  value = aws_cloudfront_distribution.processed.id
}

output "cloudfront_domain_name" {
  value = aws_cloudfront_distribution.processed.domain_name
}

output "cloudwatch_dashboard_url" {
  value = "https://${var.aws_region}.console.aws.amazon.com/cloudwatch/home?region=${var.aws_region}#dashboards:name=${aws_cloudwatch_dashboard.documents.dashboard_name}"
}

output "custom_domain_url" {
  value = local.custom_domain_set ? "https://${var.domain_name}" : null
}
