output "ingest_bucket_name" {
  value = module.storage.ingest_bucket_name
}

output "processed_bucket_name" {
  value = module.storage.processed_bucket_name
}

output "documents_table_name" {
  value = module.storage.documents_table_name
}

output "sqs_dlq_url" {
  value = module.messaging.dlq_url
}

output "lambda_function_name" {
  value = module.compute.lambda_function_name
}
