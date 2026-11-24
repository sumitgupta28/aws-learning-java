output "orders_table" {
  value = aws_dynamodb_table.orders.name
}

output "orders_stream_arn" {
  value = aws_dynamodb_table.orders.stream_arn
}

output "processed_events_table" {
  value = aws_dynamodb_table.processed_events.name
}

output "payment_queue_url" {
  value = aws_sqs_queue.payment.url
}

output "payment_dlq_url" {
  value = aws_sqs_queue.payment_dlq.url
}

output "pipe_dlq_url" {
  value = aws_sqs_queue.pipe_dlq.url
}

output "pipe_name" {
  value = aws_pipes_pipe.order_inserts_to_sqs.name
}
