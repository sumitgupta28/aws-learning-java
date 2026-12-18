provider "aws" {
  region     = var.region
  access_key = "test"
  secret_key = "test"

  skip_credentials_validation = true
  skip_requesting_account_id  = true
  skip_metadata_api_check     = true
  s3_use_path_style           = true

  endpoints {
    dynamodb = var.endpoint
    iam      = var.endpoint
    lambda   = var.endpoint
    s3       = var.endpoint
    sqs      = var.endpoint
    sts      = var.endpoint
  }
}

locals {
  ingest_bucket = "edp-phase0-ingest"
  table_name    = "edp-phase0-probe-table"
  function_name = "edp-phase0-lambda"
  dlq_name      = "edp-phase0-lambda-dlq"
  handler_jar   = "${path.module}/../lambda-probe/build/libs/lambda-probe.jar"
}

resource "aws_s3_bucket" "ingest" {
  bucket        = local.ingest_bucket
  force_destroy = true
}

resource "aws_s3_bucket_cors_configuration" "ingest" {
  bucket = aws_s3_bucket.ingest.id

  cors_rule {
    allowed_headers = ["*"]
    allowed_methods = ["PUT"]
    allowed_origins = ["http://localhost:5179"]
    expose_headers  = ["ETag"]
    max_age_seconds = 3600
  }
}

resource "aws_dynamodb_table" "probe" {
  name         = local.table_name
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "bucketAndKey"

  attribute {
    name = "bucketAndKey"
    type = "S"
  }
}

resource "aws_sqs_queue" "lambda_dlq" {
  name = local.dlq_name
}

resource "aws_iam_role" "lambda" {
  name = "edp-phase0-lambda-role"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Principal = {
        Service = "lambda.amazonaws.com"
      }
      Action = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy" "lambda" {
  name = "edp-phase0-lambda-policy"
  role = aws_iam_role.lambda.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect = "Allow"
        Action = [
          "dynamodb:PutItem"
        ]
        Resource = aws_dynamodb_table.probe.arn
      },
      {
        Effect   = "Allow"
        Action   = ["sqs:SendMessage"]
        Resource = aws_sqs_queue.lambda_dlq.arn
      },
      {
        Effect = "Allow"
        Action = [
          "logs:CreateLogGroup",
          "logs:CreateLogStream",
          "logs:PutLogEvents"
        ]
        Resource = "arn:aws:logs:${var.region}:000000000000:log-group:/aws/lambda/${local.function_name}:*"
      }
    ]
  })
}

resource "aws_lambda_function" "probe" {
  function_name    = local.function_name
  role             = aws_iam_role.lambda.arn
  runtime          = "java21"
  handler          = "com.example.document.phase0.ProbeHandler::handleRequest"
  filename         = local.handler_jar
  source_code_hash = filebase64sha256(local.handler_jar)

  timeout     = 30
  memory_size = 512

  dead_letter_config {
    target_arn = aws_sqs_queue.lambda_dlq.arn
  }

  environment {
    variables = {
      AWS_ENDPOINT_URL = var.lambda_endpoint
      PROBE_TABLE_NAME = aws_dynamodb_table.probe.name
    }
  }

  depends_on = [aws_iam_role_policy.lambda]
}

resource "aws_lambda_permission" "allow_s3" {
  statement_id  = "edp-phase0-allow-s3"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.probe.function_name
  principal     = "s3.amazonaws.com"
  source_arn    = aws_s3_bucket.ingest.arn
}

resource "aws_lambda_function_event_invoke_config" "probe" {
  function_name                = aws_lambda_function.probe.function_name
  maximum_retry_attempts       = 1
  maximum_event_age_in_seconds = 300
}

resource "aws_s3_bucket_notification" "ingest" {
  bucket = aws_s3_bucket.ingest.id

  lambda_function {
    lambda_function_arn = aws_lambda_function.probe.arn
    events              = ["s3:ObjectCreated:*"]
  }

  depends_on = [aws_lambda_permission.allow_s3]
}
