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
    pipes    = var.endpoint
    iam      = var.endpoint
    sts      = var.endpoint
  }
}

# The orders table is the outbox: every committed write lands on its stream.
# NEW_AND_OLD_IMAGES so the Pipe can read the new item from dynamodb.NewImage.
resource "aws_dynamodb_table" "orders" {
  name         = var.orders_table
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "orderId"

  stream_enabled   = true
  stream_view_type = "NEW_AND_OLD_IMAGES"

  attribute {
    name = "orderId"
    type = "S"
  }
}

# Consumer-side idempotency: one item per stream eventID already applied.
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

# Stream records the Pipe cannot deliver to SQS after its retries end up here instead of being lost
# when the 24h stream retention runs out.
resource "aws_sqs_queue" "pipe_dlq" {
  name = "${var.pipe_name}-dlq"
}

# Role the Pipe assumes: read the orders stream, send to the target queue and the pipe DLQ.
resource "aws_iam_role" "pipe" {
  name = var.pipe_name

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "pipes.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy" "pipe" {
  name = "${var.pipe_name}-policy"
  role = aws_iam_role.pipe.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect = "Allow"
        Action = [
          "dynamodb:DescribeStream",
          "dynamodb:GetRecords",
          "dynamodb:GetShardIterator",
          "dynamodb:ListStreams",
        ]
        Resource = aws_dynamodb_table.orders.stream_arn
      },
      {
        Effect   = "Allow"
        Action   = "sqs:SendMessage"
        Resource = [aws_sqs_queue.payment.arn, aws_sqs_queue.pipe_dlq.arn]
      },
    ]
  })
}

# The relay. Replaces the polling OutboxRelay of the table variant:
# orders stream --(only INSERT)--> reshape to PaymentEvent JSON --> SQS.
resource "aws_pipes_pipe" "order_inserts_to_sqs" {
  name          = var.pipe_name
  role_arn      = aws_iam_role.pipe.arn
  source        = aws_dynamodb_table.orders.stream_arn
  target        = aws_sqs_queue.payment.arn
  desired_state = "RUNNING"

  source_parameters {
    dynamodb_stream_parameters {
      starting_position      = "TRIM_HORIZON"
      batch_size             = 1
      maximum_retry_attempts = 3

      dead_letter_config {
        arn = aws_sqs_queue.pipe_dlq.arn
      }
    }

    # MODIFY records (e.g. the listener setting status = PAID) must not produce new payment events.
    filter_criteria {
      filter {
        pattern = jsonencode({ eventName = ["INSERT"] })
      }
    }
  }

  # Without this the SQS body would be the raw stream envelope, which does not match PaymentEvent.
  # eventID is unique per stream record and stable across retries: the consumer's idempotency key.
  target_parameters {
    input_template = "{\"eventId\": <$.eventID>, \"orderId\": <$.dynamodb.NewImage.orderId.S>, \"amount\": <$.dynamodb.NewImage.price.N>}"
  }

  depends_on = [aws_iam_role_policy.pipe]
}
