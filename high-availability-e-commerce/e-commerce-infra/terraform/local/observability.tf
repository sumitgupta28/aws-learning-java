resource "aws_cloudwatch_log_group" "order_service" {
  name              = "/ecs/${local.prefix}/order-service"
  retention_in_days = 7
}

