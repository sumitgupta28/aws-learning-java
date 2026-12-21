output "dlq_url" {
  value = aws_sqs_queue.processor_dlq.url
}

output "dlq_arn" {
  value = aws_sqs_queue.processor_dlq.arn
}

output "dlq_name" {
  value = aws_sqs_queue.processor_dlq.name
}
