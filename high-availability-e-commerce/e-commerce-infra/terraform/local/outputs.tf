output "database_endpoint" {
  description = "RDS endpoint returned by Floci"
  value       = aws_db_instance.orders.endpoint
}

output "database_port" {
  description = "RDS proxy port returned by Floci"
  value       = var.rds_proxy_port
}

output "carts_table" {
  value = aws_dynamodb_table.carts.name
}

output "idempotency_table" {
  value = aws_dynamodb_table.order_idempotency.name
}

output "ecs_cluster" {
  value = aws_ecs_cluster.main.name
}

output "ecs_service" {
  value = aws_ecs_service.order_service.name
}

output "ecr_repository_url" {
  value = aws_ecr_repository.order_service.repository_url
}

output "tooling_instance_id" {
  value = aws_instance.tooling.id
}

output "private_zone_id" {
  value = aws_route53_zone.private.zone_id
}

