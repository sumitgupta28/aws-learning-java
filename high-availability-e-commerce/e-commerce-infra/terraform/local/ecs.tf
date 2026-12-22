resource "aws_ecs_cluster" "main" {
  name = "${local.prefix}-cluster"

  setting {
    name  = "containerInsights"
    value = "enabled"
  }
}

resource "aws_ecs_task_definition" "order_service" {
  family                   = "${local.prefix}-order-service"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_execution.arn
  task_role_arn            = aws_iam_role.order_task.arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "ARM64"
  }

  container_definitions = jsonencode([
    {
      name      = "order-service"
      image     = var.ecs_image
      essential = true

      portMappings = [
        {
          containerPort = 8099
          hostPort      = 8099
          protocol      = "tcp"
        }
      ]

      environment = [
        {
          name  = "SPRING_PROFILES_ACTIVE"
          value = "local"
        },
        {
          name  = "AWS_ENDPOINT_URL"
          value = var.container_floci_endpoint
        },
        {
          name  = "AWS_REGION"
          value = var.aws_region
        },
        {
          name  = "AWS_ACCESS_KEY_ID"
          value = "test"
        },
        {
          name  = "AWS_SECRET_ACCESS_KEY"
          value = "test"
        },
        {
          name  = "SPRING_DATASOURCE_URL"
          value = "jdbc:postgresql://${var.rds_proxy_host}:${var.rds_proxy_port}/orderdb"
        },
        {
          name  = "SPRING_DATASOURCE_USERNAME"
          value = "orderapp"
        },
        {
          name  = "SPRING_DATASOURCE_PASSWORD"
          value = "orderapp123"
        },
        {
          name  = "CARTS_TABLE_NAME"
          value = aws_dynamodb_table.carts.name
        },
        {
          name  = "IDEMPOTENCY_TABLE_NAME"
          value = aws_dynamodb_table.order_idempotency.name
        }
      ]

      healthCheck = {
        command     = ["CMD-SHELL", "bash -c 'exec 3<>/dev/tcp/127.0.0.1/8099'"]
        interval    = 10
        timeout     = 5
        retries     = 5
        startPeriod = 30
      }

      logConfiguration = {
        logDriver = "awslogs"
        options = {
          "awslogs-group"         = aws_cloudwatch_log_group.order_service.name
          "awslogs-region"        = var.aws_region
          "awslogs-stream-prefix" = "order-service"
        }
      }
    }
  ])
}

resource "aws_ecs_service" "order_service" {
  name                              = "${local.prefix}-order-service"
  cluster                           = aws_ecs_cluster.main.id
  task_definition                   = aws_ecs_task_definition.order_service.arn
  desired_count                     = var.desired_count
  launch_type                       = "FARGATE"
  health_check_grace_period_seconds = 60

  network_configuration {
    subnets          = [for subnet in aws_subnet.application : subnet.id]
    security_groups  = [aws_security_group.application.id]
    assign_public_ip = false
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }
}

