# Registration events: registration-service -> main queue -> notification-worker.
# After 3 failed receives a message moves to the DLQ.

resource "aws_sqs_queue" "registration_dlq" {
  name                      = "${var.project_name}-user-registration-dlq"
  message_retention_seconds = 1209600 # 14 days, time to inspect and redrive
}

resource "aws_sqs_queue" "registration" {
  name                       = "${var.project_name}-user-registration-queue"
  visibility_timeout_seconds = 30
  receive_wait_time_seconds  = 20 # long polling by default
  message_retention_seconds  = 345600

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.registration_dlq.arn
    maxReceiveCount     = 3
  })
}

resource "aws_sqs_queue_redrive_allow_policy" "registration_dlq" {
  queue_url = aws_sqs_queue.registration_dlq.id

  redrive_allow_policy = jsonencode({
    redrivePermission = "byQueue"
    sourceQueueArns   = [aws_sqs_queue.registration.arn]
  })
}

# Welcome notifications published by notification-worker.
resource "aws_sns_topic" "welcome" {
  name = "${var.project_name}-user-welcome-topic"
}

resource "aws_sns_topic_subscription" "welcome_email" {
  count     = var.notification_test_email == "" ? 0 : 1
  topic_arn = aws_sns_topic.welcome.arn
  protocol  = "email"
  endpoint  = var.notification_test_email
}

# Audit queue subscribed to the topic: makes every welcome notification inspectable
# (aws sqs receive-message) in Floci, where no email is actually sent.
resource "aws_sqs_queue" "welcome_audit" {
  name                      = "${var.project_name}-user-welcome-audit-queue"
  message_retention_seconds = 86400
}

resource "aws_sqs_queue_policy" "welcome_audit" {
  queue_url = aws_sqs_queue.welcome_audit.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "AllowWelcomeTopic"
      Effect    = "Allow"
      Principal = { Service = "sns.amazonaws.com" }
      Action    = "sqs:SendMessage"
      Resource  = aws_sqs_queue.welcome_audit.arn
      Condition = { ArnEquals = { "aws:SourceArn" = aws_sns_topic.welcome.arn } }
    }]
  })
}

resource "aws_sns_topic_subscription" "welcome_audit" {
  topic_arn            = aws_sns_topic.welcome.arn
  protocol             = "sqs"
  endpoint             = aws_sqs_queue.welcome_audit.arn
  raw_message_delivery = true
}
