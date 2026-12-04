output "registration_queue_url" {
  value = aws_sqs_queue.registration.url
}

output "registration_queue_arn" {
  value = aws_sqs_queue.registration.arn
}

output "registration_dlq_url" {
  value = aws_sqs_queue.registration_dlq.url
}

output "welcome_topic_arn" {
  value = aws_sns_topic.welcome.arn
}

output "welcome_audit_queue_url" {
  description = "Every welcome notification also lands here (raw delivery)."
  value       = aws_sqs_queue.welcome_audit.url
}

output "ecr_repository_urls" {
  value = { for name, repo in aws_ecr_repository.service : name => repo.repository_url }
}

output "ecs_cluster_name" {
  value = aws_ecs_cluster.main.name
}

output "alb_url" {
  value = "http://${aws_lb.main.dns_name}"
}

output "db_jdbc_url" {
  value = local.db_jdbc_url
}
