resource "aws_ecs_cluster" "main" {
  name = "${var.project_name}-cluster"

  setting {
    name  = "containerInsights"
    value = "enabled"
  }
}

resource "aws_cloudwatch_log_group" "service" {
  for_each          = local.services
  name              = "/ecs/${var.project_name}/${each.key}"
  retention_in_days = 14
}

locals {
  image = { for name, repo in aws_ecr_repository.service : name => "${repo.repository_url}:${var.image_tag}" }

  # Floci mode: point the SDKs at the emulator. Real AWS: the variable is not set at all, so the SDK uses the
  # regional endpoints and the task role (an empty AWS_ENDPOINT_URL would be ambiguous to the AWS SDK).
  aws_env = concat(
    [{ name = "AWS_REGION", value = var.aws_region }],
    local.is_local ? [{ name = "AWS_ENDPOINT_URL", value = var.container_aws_endpoint_url }] : [],
  )

  # Floci mode has no task images and nothing to schedule them on: keep the definitions, run no tasks.
  service_desired_count = local.is_local ? 0 : var.desired_count

  log_options = {
    for name in local.services : name => {
      "awslogs-group"         = aws_cloudwatch_log_group.service[name].name
      "awslogs-region"        = var.aws_region
      "awslogs-stream-prefix" = name
    }
  }
}

# --- Task definitions --------------------------------------------------------------------------------

resource "aws_ecs_task_definition" "frontend" {
  family                   = "${var.project_name}-frontend"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = 256
  memory                   = 512
  execution_role_arn       = aws_iam_role.execution.arn
  task_role_arn            = aws_iam_role.frontend_task.arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  container_definitions = jsonencode([{
    name         = "frontend"
    image        = local.image["frontend"]
    essential    = true
    portMappings = [{ containerPort = 80, protocol = "tcp" }]
    # API_UPSTREAM stays unset: the ALB routes /api/* straight to registration-service.
    environment = []
    healthCheck = {
      command     = ["CMD-SHELL", "wget -qO- http://127.0.0.1/healthz || exit 1"]
      interval    = 15
      timeout     = 3
      retries     = 3
      startPeriod = 10
    }
    logConfiguration = { logDriver = "awslogs", options = local.log_options["frontend"] }
  }])
}

resource "aws_ecs_task_definition" "registration" {
  family                   = "${var.project_name}-registration-service"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.task_cpu
  memory                   = var.task_memory
  execution_role_arn       = aws_iam_role.registration_execution.arn
  task_role_arn            = aws_iam_role.registration_task.arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  container_definitions = jsonencode([{
    name         = "registration-service"
    image        = local.image["registration-service"]
    essential    = true
    portMappings = [{ containerPort = 8080, protocol = "tcp" }]
    environment = concat(local.aws_env, [
      { name = "SPRING_DATASOURCE_URL", value = local.db_jdbc_url },
      { name = "SPRING_DATASOURCE_USERNAME", value = var.db_username },
      { name = "SQS_QUEUE_URL", value = aws_sqs_queue.registration.url },
      ], local.is_local ? [
      { name = "SPRING_DATASOURCE_PASSWORD", value = var.local_db_password },
    ] : [])
    # Real AWS: the password is injected from the RDS-managed secret, never stored in the task definition.
    secrets = local.is_local ? [] : [
      { name = "SPRING_DATASOURCE_PASSWORD", valueFrom = "${local.db_secret_arn}:password::" },
    ]
    healthCheck = {
      command     = ["CMD-SHELL", "wget -qO- http://127.0.0.1:8080/actuator/health || exit 1"]
      interval    = 15
      timeout     = 5
      retries     = 3
      startPeriod = 60
    }
    logConfiguration = { logDriver = "awslogs", options = local.log_options["registration-service"] }
  }])
}

resource "aws_ecs_task_definition" "worker" {
  family                   = "${var.project_name}-notification-worker"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.task_cpu
  memory                   = var.task_memory
  execution_role_arn       = aws_iam_role.execution.arn
  task_role_arn            = aws_iam_role.worker_task.arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  container_definitions = jsonencode([{
    name         = "notification-worker"
    image        = local.image["notification-worker"]
    essential    = true
    portMappings = [{ containerPort = 8081, protocol = "tcp" }]
    environment = concat(local.aws_env, [
      { name = "SQS_QUEUE_URL", value = aws_sqs_queue.registration.url },
      { name = "SNS_TOPIC_ARN", value = aws_sns_topic.welcome.arn },
    ])
    healthCheck = {
      command     = ["CMD-SHELL", "wget -qO- http://127.0.0.1:8081/actuator/health || exit 1"]
      interval    = 15
      timeout     = 5
      retries     = 3
      startPeriod = 60
    }
    logConfiguration = { logDriver = "awslogs", options = local.log_options["notification-worker"] }
  }])
}

# --- Services ----------------------------------------------------------------------------------------

resource "aws_ecs_service" "frontend" {
  name            = "${var.project_name}-frontend"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.frontend.arn
  desired_count   = local.service_desired_count
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = aws_subnet.public[*].id
    security_groups  = [aws_security_group.frontend.id]
    assign_public_ip = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.frontend.arn
    container_name   = "frontend"
    container_port   = 80
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  depends_on = [aws_lb_listener.http]
}

resource "aws_ecs_service" "registration" {
  name                              = "${var.project_name}-registration-service"
  cluster                           = aws_ecs_cluster.main.id
  task_definition                   = aws_ecs_task_definition.registration.arn
  desired_count                     = local.service_desired_count
  launch_type                       = "FARGATE"
  health_check_grace_period_seconds = 90 # JVM + Flyway start-up

  network_configuration {
    subnets          = aws_subnet.public[*].id
    security_groups  = [aws_security_group.registration.id]
    assign_public_ip = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.registration.arn
    container_name   = "registration-service"
    container_port   = 8080
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  depends_on = [aws_lb_listener_rule.api]
}

resource "aws_ecs_service" "worker" {
  name            = "${var.project_name}-notification-worker"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.worker.arn
  desired_count   = local.service_desired_count
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = aws_subnet.public[*].id
    security_groups  = [aws_security_group.worker.id]
    assign_public_ip = true
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }
}
