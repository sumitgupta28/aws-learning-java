output "ingest_bucket" {
  value = aws_s3_bucket.ingest.id
}

output "probe_table" {
  value = aws_dynamodb_table.probe.name
}

output "lambda_function" {
  value = aws_lambda_function.probe.function_name
}

output "lambda_dlq_url" {
  value = aws_sqs_queue.lambda_dlq.url
}
