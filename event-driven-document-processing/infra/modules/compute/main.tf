resource "aws_iam_role" "processor" {
  name = "${var.name_prefix}-processor-role"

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

resource "aws_iam_role_policy" "processor" {
  name = "${var.name_prefix}-processor-policy"
  role = aws_iam_role.processor.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = ["s3:GetObject"]
        Resource = "${var.ingest_bucket_arn}/*"
      },
      {
        Effect   = "Allow"
        Action   = ["s3:PutObject"]
        Resource = "${var.processed_bucket_arn}/*"
      },
      {
        Effect = "Allow"
        Action = [
          "dynamodb:GetItem",
          "dynamodb:UpdateItem"
        ]
        Resource = var.documents_table_arn
      },
      {
        Effect   = "Allow"
        Action   = ["sqs:SendMessage"]
        Resource = var.dlq_arn
      },
      {
        Effect = "Allow"
        Action = [
          "logs:CreateLogGroup",
          "logs:CreateLogStream",
          "logs:PutLogEvents"
        ]
        Resource = "arn:aws:logs:${var.aws_region}:*:log-group:/aws/lambda/${var.name_prefix}-processor:*"
      }
    ]
  })
}

resource "aws_lambda_function" "processor" {
  function_name    = "${var.name_prefix}-processor"
  role             = aws_iam_role.processor.arn
  runtime          = "java21"
  handler          = "com.example.document.processor.DocumentLambdaHandler::handleRequest"
  filename         = var.lambda_jar_path
  source_code_hash = filebase64sha256(var.lambda_jar_path)
  timeout          = var.lambda_timeout_seconds
  memory_size      = var.lambda_memory_mb

  dead_letter_config {
    target_arn = var.dlq_arn
  }

  environment {
    variables = merge({
      AWS_REGION                = var.aws_region
      DOCUMENT_INGEST_BUCKET    = var.ingest_bucket_name
      DOCUMENT_PROCESSED_BUCKET = var.processed_bucket_name
      DOCUMENT_TABLE_NAME       = var.documents_table_name
      }, var.lambda_endpoint_url == "" ? {} : {
      AWS_ENDPOINT_URL = var.lambda_endpoint_url
    })
  }

  depends_on = [aws_iam_role_policy.processor]
}

resource "aws_lambda_permission" "allow_ingest_bucket" {
  statement_id  = "AllowS3ObjectCreated"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.processor.function_name
  principal     = "s3.amazonaws.com"
  source_arn    = var.ingest_bucket_arn
}

resource "aws_lambda_function_event_invoke_config" "processor" {
  function_name                = aws_lambda_function.processor.function_name
  maximum_retry_attempts       = var.maximum_retry_attempts
  maximum_event_age_in_seconds = 300
}

resource "aws_s3_bucket_notification" "ingest" {
  bucket = var.ingest_bucket_name

  lambda_function {
    lambda_function_arn = aws_lambda_function.processor.arn
    events              = ["s3:ObjectCreated:*"]
  }

  depends_on = [aws_lambda_permission.allow_ingest_bucket]
}
