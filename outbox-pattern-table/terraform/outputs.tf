output "orders_table" {
  value = aws_dynamodb_table.orders.name
}

output "outbox_table" {
  value = aws_dynamodb_table.outbox_events.name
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
