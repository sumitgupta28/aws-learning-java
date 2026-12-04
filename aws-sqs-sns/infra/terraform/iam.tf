# Execution roles: used by the ECS agent (pull from ECR, write logs, read the DB secret).
# Task roles: used by the application code (SQS/SNS), one per service with only the calls it makes.

data "aws_iam_policy_document" "ecs_tasks_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

# --- Execution roles ---------------------------------------------------------------------------------

resource "aws_iam_role" "execution" {
  name               = "${var.project_name}-ecs-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role_policy_attachment" "execution" {
  role       = aws_iam_role.execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

# registration-service additionally needs to read the RDS-managed secret; the other services must not.
resource "aws_iam_role" "registration_execution" {
  name               = "${var.project_name}-registration-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role_policy_attachment" "registration_execution" {
  role       = aws_iam_role.registration_execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

data "aws_iam_policy_document" "registration_execution_secret" {
  count = local.is_local ? 0 : 1

  statement {
    sid       = "ReadDbSecret"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [local.db_secret_arn]
  }
}

resource "aws_iam_role_policy" "registration_execution_secret" {
  count  = local.is_local ? 0 : 1
  name   = "read-db-secret"
  role   = aws_iam_role.registration_execution.id
  policy = data.aws_iam_policy_document.registration_execution_secret[0].json
}

# --- Task roles --------------------------------------------------------------------------------------

resource "aws_iam_role" "frontend_task" {
  name               = "${var.project_name}-frontend-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role" "registration_task" {
  name               = "${var.project_name}-registration-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

data "aws_iam_policy_document" "registration_task" {
  statement {
    sid       = "PublishRegistrationEvents"
    actions   = ["sqs:SendMessage", "sqs:GetQueueUrl"]
    resources = [aws_sqs_queue.registration.arn]
  }
}

resource "aws_iam_role_policy" "registration_task" {
  name   = "sqs-send"
  role   = aws_iam_role.registration_task.id
  policy = data.aws_iam_policy_document.registration_task.json
}

resource "aws_iam_role" "worker_task" {
  name               = "${var.project_name}-worker-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

data "aws_iam_policy_document" "worker_task" {
  statement {
    sid = "ConsumeRegistrationEvents"
    actions = [
      "sqs:ReceiveMessage",
      "sqs:DeleteMessage",
      "sqs:ChangeMessageVisibility",
      "sqs:GetQueueUrl",
    ]
    resources = [aws_sqs_queue.registration.arn]
  }

  statement {
    sid       = "PublishWelcomeNotifications"
    actions   = ["sns:Publish"]
    resources = [aws_sns_topic.welcome.arn]
  }
}

resource "aws_iam_role_policy" "worker_task" {
  name   = "sqs-consume-sns-publish"
  role   = aws_iam_role.worker_task.id
  policy = data.aws_iam_policy_document.worker_task.json
}
