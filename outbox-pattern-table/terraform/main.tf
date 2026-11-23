# Local Floci emulator: static dummy credentials, every AWS call sent to var.endpoint.
provider "aws" {
  region     = var.region
  access_key = "test"
  secret_key = "test"

  skip_credentials_validation = true
  skip_requesting_account_id  = true
  skip_metadata_api_check     = true

  endpoints {
    dynamodb = var.endpoint
    sqs      = var.endpoint
  }
}

resource "aws_dynamodb_table" "orders" {
  name         = var.orders_table
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "orderId"

  attribute {
    name = "orderId"
    type = "S"
  }
}

# Outbox table. The relay polls the GSI: partition "Order#READY#<shard>", sort key nextAttemptAt <= now.
resource "aws_dynamodb_table" "outbox_events" {
  name         = var.outbox_table
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "eventId"

  attribute {
    name = "eventId"
    type = "S"
  }

  attribute {
    name = "aggregationTypeStatus"
    type = "S"
  }

  attribute {
    name = "nextAttemptAt"
    type = "N"
  }

  global_secondary_index {
    name            = "aggregationTypeStatus-index"
    hash_key        = "aggregationTypeStatus"
    range_key       = "nextAttemptAt"
    projection_type = "ALL"
  }

  # SENT events get ttl = now + 1 day, so DynamoDB deletes them eventually.
  ttl {
    attribute_name = "ttl"
    enabled        = true
  }
}

# Consumer-side idempotency: one item per eventId already applied.
resource "aws_dynamodb_table" "processed_events" {
  name         = var.processed_events_table
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "eventId"

  attribute {
    name = "eventId"
    type = "S"
  }
}

resource "aws_sqs_queue" "payment_dlq" {
  name = "${var.payment_queue}-dlq"
}

resource "aws_sqs_queue" "payment" {
  name = var.payment_queue

  # A message the payment listener fails to handle 3 times moves to the DLQ.
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.payment_dlq.arn
    maxReceiveCount     = 3
  })
}
