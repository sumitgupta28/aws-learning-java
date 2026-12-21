provider "aws" {
  region = var.aws_region
}

locals {
  name_prefix       = "edp-${var.environment}"
  custom_domain_set = var.domain_name != ""
}

module "storage" {
  source = "../../modules/storage"

  name_prefix                    = local.name_prefix
  frontend_origin                = var.frontend_origin
  force_destroy                  = false
  point_in_time_recovery_enabled = true
}

module "messaging" {
  source = "../../modules/messaging"

  name_prefix = local.name_prefix
}

module "compute" {
  source = "../../modules/compute"

  name_prefix            = local.name_prefix
  ingest_bucket_name     = module.storage.ingest_bucket_name
  ingest_bucket_arn      = module.storage.ingest_bucket_arn
  processed_bucket_name  = module.storage.processed_bucket_name
  processed_bucket_arn   = module.storage.processed_bucket_arn
  documents_table_name   = module.storage.documents_table_name
  documents_table_arn    = module.storage.documents_table_arn
  dlq_arn                = module.messaging.dlq_arn
  lambda_jar_path        = var.lambda_jar_path
  aws_region             = var.aws_region
  lambda_memory_mb       = 1024
  lambda_timeout_seconds = 120

  depends_on = [module.storage, module.messaging]
}

resource "aws_cloudfront_origin_access_control" "processed" {
  name                              = "${local.name_prefix}-processed-oac"
  description                       = "OAC for private processed document assets"
  origin_access_control_origin_type = "s3"
  signing_behavior                  = "always"
  signing_protocol                  = "sigv4"
}

resource "aws_cloudfront_distribution" "processed" {
  comment             = "${local.name_prefix} processed assets"
  enabled             = true
  is_ipv6_enabled     = true
  price_class         = "PriceClass_100"
  default_root_object = ""
  aliases             = local.custom_domain_set ? [var.domain_name] : []

  origin {
    domain_name              = "${module.storage.processed_bucket_name}.s3.${var.aws_region}.amazonaws.com"
    origin_id                = "processed-s3"
    origin_access_control_id = aws_cloudfront_origin_access_control.processed.id
  }

  default_cache_behavior {
    allowed_methods        = ["GET", "HEAD"]
    cached_methods         = ["GET", "HEAD"]
    target_origin_id       = "processed-s3"
    viewer_protocol_policy = "redirect-to-https"
    compress               = true

    forwarded_values {
      query_string = false
      cookies {
        forward = "none"
      }
    }
  }

  restrictions {
    geo_restriction {
      restriction_type = "none"
    }
  }

  dynamic "viewer_certificate" {
    for_each = local.custom_domain_set ? [1] : []
    content {
      acm_certificate_arn      = var.acm_certificate_arn
      ssl_support_method       = "sni-only"
      minimum_protocol_version = "TLSv1.2_2021"
    }
  }

  dynamic "viewer_certificate" {
    for_each = local.custom_domain_set ? [] : [1]
    content {
      cloudfront_default_certificate = true
    }
  }

  depends_on = [module.storage]
}

resource "aws_s3_bucket_policy" "processed_cloudfront" {
  bucket = module.storage.processed_bucket_name

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid    = "AllowCloudFrontServicePrincipal"
      Effect = "Allow"
      Principal = {
        Service = "cloudfront.amazonaws.com"
      }
      Action   = "s3:GetObject"
      Resource = "${module.storage.processed_bucket_arn}/*"
      Condition = {
        StringEquals = {
          "AWS:SourceArn" = aws_cloudfront_distribution.processed.arn
        }
      }
    }]
  })
}

data "aws_route53_zone" "selected" {
  count        = local.custom_domain_set ? 1 : 0
  name         = var.hosted_zone_name
  private_zone = false
}

resource "aws_route53_record" "documents" {
  count   = local.custom_domain_set ? 1 : 0
  zone_id = data.aws_route53_zone.selected[0].zone_id
  name    = var.domain_name
  type    = "A"

  alias {
    name                   = aws_cloudfront_distribution.processed.domain_name
    zone_id                = aws_cloudfront_distribution.processed.hosted_zone_id
    evaluate_target_health = false
  }
}

resource "aws_sns_topic" "alarms" {
  count = var.alert_email == "" ? 0 : 1
  name  = "${local.name_prefix}-alarms"
}

resource "aws_sns_topic_subscription" "email" {
  count     = var.alert_email == "" ? 0 : 1
  topic_arn = aws_sns_topic.alarms[0].arn
  protocol  = "email"
  endpoint  = var.alert_email
}

resource "aws_cloudwatch_metric_alarm" "lambda_errors" {
  alarm_name          = "${local.name_prefix}-lambda-errors"
  comparison_operator = "GreaterThanOrEqualToThreshold"
  evaluation_periods  = 1
  metric_name         = "Errors"
  namespace           = "AWS/Lambda"
  period              = 300
  statistic           = "Sum"
  threshold           = var.lambda_error_threshold
  treat_missing_data  = "notBreaching"
  alarm_actions       = aws_sns_topic.alarms[*].arn

  dimensions = {
    FunctionName = module.compute.lambda_function_name
  }
}

resource "aws_cloudwatch_metric_alarm" "lambda_duration_p95" {
  alarm_name          = "${local.name_prefix}-lambda-duration-p95"
  comparison_operator = "GreaterThanOrEqualToThreshold"
  evaluation_periods  = 2
  metric_name         = "Duration"
  namespace           = "AWS/Lambda"
  period              = 300
  extended_statistic  = "p95"
  threshold           = var.lambda_duration_threshold_ms
  treat_missing_data  = "notBreaching"
  alarm_actions       = aws_sns_topic.alarms[*].arn

  dimensions = {
    FunctionName = module.compute.lambda_function_name
  }
}

resource "aws_cloudwatch_metric_alarm" "dlq_visible_messages" {
  alarm_name          = "${local.name_prefix}-dlq-visible-messages"
  comparison_operator = "GreaterThanOrEqualToThreshold"
  evaluation_periods  = 1
  metric_name         = "ApproximateNumberOfMessagesVisible"
  namespace           = "AWS/SQS"
  period              = 300
  statistic           = "Maximum"
  threshold           = var.dlq_message_threshold
  treat_missing_data  = "notBreaching"
  alarm_actions       = aws_sns_topic.alarms[*].arn

  dimensions = {
    QueueName = module.messaging.dlq_name
  }
}

resource "aws_cloudwatch_dashboard" "documents" {
  dashboard_name = "${local.name_prefix}-documents"

  dashboard_body = jsonencode({
    widgets = [
      {
        type   = "metric"
        x      = 0
        y      = 0
        width  = 12
        height = 6
        properties = {
          title  = "Lambda invocations, errors, and duration"
          region = var.aws_region
          metrics = [
            ["AWS/Lambda", "Invocations", "FunctionName", module.compute.lambda_function_name],
            [".", "Errors", ".", "."],
            [".", "Duration", ".", ".", { stat = "p95" }]
          ]
        }
      },
      {
        type   = "metric"
        x      = 12
        y      = 0
        width  = 12
        height = 6
        properties = {
          title  = "DLQ visible messages"
          region = var.aws_region
          metrics = [
            ["AWS/SQS", "ApproximateNumberOfMessagesVisible", "QueueName", module.messaging.dlq_name]
          ]
        }
      },
      {
        type   = "metric"
        x      = 0
        y      = 6
        width  = 24
        height = 6
        properties = {
          title  = "DynamoDB capacity consumption"
          region = var.aws_region
          metrics = [
            ["AWS/DynamoDB", "ConsumedReadCapacityUnits", "TableName", module.storage.documents_table_name],
            [".", "ConsumedWriteCapacityUnits", ".", "."]
          ]
        }
      }
    ]
  })
}

check "custom_domain_configuration" {
  assert {
    condition = !local.custom_domain_set || (
      var.hosted_zone_name != "" && var.acm_certificate_arn != ""
    )
    error_message = "domain_name requires hosted_zone_name and an issued us-east-1 acm_certificate_arn."
  }
}
