variable "aws_region" {
  description = "AWS region for application resources."
  type        = string
  default     = "us-east-1"
}

variable "environment" {
  description = "Short environment identifier used in resource names."
  type        = string
  default     = "prod"
}

variable "frontend_origin" {
  description = "Exact frontend origin allowed for direct S3 PUT uploads."
  type        = string
}

variable "lambda_jar_path" {
  description = "Path to the Phase 3 Shadow JAR."
  type        = string
  default     = "../../../processor-lambda/build/libs/document-processor.jar"
}

variable "domain_name" {
  description = "Optional CloudFront custom domain. Empty disables Route 53."
  type        = string
  default     = ""
}

variable "hosted_zone_name" {
  description = "Route 53 hosted zone containing domain_name."
  type        = string
  default     = ""
}

variable "acm_certificate_arn" {
  description = "Issued us-east-1 ACM certificate for the custom domain."
  type        = string
  default     = ""
}

variable "alert_email" {
  description = "Optional email subscriber for CloudWatch alarms."
  type        = string
  default     = ""
}

variable "lambda_error_threshold" {
  type    = number
  default = 1
}

variable "lambda_duration_threshold_ms" {
  type    = number
  default = 60000
}

variable "dlq_message_threshold" {
  type    = number
  default = 1
}
