resource "aws_sqs_queue" "processor_dlq" {
  name                      = "${var.name_prefix}-processor-dlq"
  message_retention_seconds = var.message_retention_seconds
}
