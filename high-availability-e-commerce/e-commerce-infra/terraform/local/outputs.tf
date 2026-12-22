output "database_endpoint" {
  description = "RDS endpoint returned by Floci"
  value       = aws_db_instance.orders.endpoint
}

output "database_port" {
  description = "RDS proxy port returned by Floci"
  value       = aws_db_instance.orders.port
}

output "carts_table" {
  value = aws_dynamodb_table.carts.name
}

output "idempotency_table" {
  value = aws_dynamodb_table.order_idempotency.name
}

